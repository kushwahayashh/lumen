/**
 * Continuous 60/120fps D-pad scroll controller.
 *
 * Unlike native `scrollIntoView({ behavior: 'smooth' })` — which restarts its
 * easing curve from zero velocity on every key repeat and stutters during holds
 * — this keeps a live target per scroll container and smoothly approaches it
 * with frame-rate-independent exponential damping.
 */

type ScrollState = {
  targetTop: number | null
  targetLeft: number | null
  rafId: number | null
  lastTime: number
  speed: number
}

const states = new WeakMap<HTMLElement, ScrollState>()
const attachedListeners = new WeakSet<HTMLElement>()

function getState(el: HTMLElement): ScrollState {
  let st = states.get(el)
  if (!st) {
    st = {
      targetTop: null,
      targetLeft: null,
      rafId: null,
      lastTime: 0,
      speed: 14,
    }
    states.set(el, st)
  }
  if (!attachedListeners.has(el)) {
    attachedListeners.add(el)
    const cancelOnManual = () => cancelScroll(el)
    el.addEventListener('wheel', cancelOnManual, { passive: true })
    el.addEventListener('touchstart', cancelOnManual, { passive: true })
  }
  return st
}

export function cancelScroll(el: HTMLElement) {
  const st = states.get(el)
  if (!st) return
  if (st.rafId != null) {
    cancelAnimationFrame(st.rafId)
    st.rafId = null
  }
  st.targetTop = null
  st.targetLeft = null
}

function clamp(v: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, v))
}

export function animateScroll(
  el: HTMLElement,
  target: { top?: number; left?: number },
  opts?: { instant?: boolean; speed?: number },
) {
  const maxTop = Math.max(0, el.scrollHeight - el.clientHeight)
  const maxLeft = Math.max(0, el.scrollWidth - el.clientWidth)

  if (opts?.instant) {
    cancelScroll(el)
    if (target.top != null) el.scrollTop = clamp(target.top, 0, maxTop)
    if (target.left != null) el.scrollLeft = clamp(target.left, 0, maxLeft)
    return
  }

  const st = getState(el)
  if (opts?.speed) st.speed = opts.speed
  if (target.top != null) st.targetTop = clamp(target.top, 0, maxTop)
  if (target.left != null) st.targetLeft = clamp(target.left, 0, maxLeft)

  if (st.rafId != null) return

  st.lastTime = performance.now()
  const tick = (now: number) => {
    const dt = Math.min(0.05, Math.max(0.001, (now - st.lastTime) / 1000))
    st.lastTime = now
    const alpha = 1 - Math.exp(-st.speed * dt)
    let active = false

    if (st.targetTop != null) {
      const diff = st.targetTop - el.scrollTop
      if (Math.abs(diff) <= 0.6) {
        el.scrollTop = st.targetTop
        st.targetTop = null
      } else {
        el.scrollTop += diff * alpha
        active = true
      }
    }

    if (st.targetLeft != null) {
      const diff = st.targetLeft - el.scrollLeft
      if (Math.abs(diff) <= 0.6) {
        el.scrollLeft = st.targetLeft
        st.targetLeft = null
      } else {
        el.scrollLeft += diff * alpha
        active = true
      }
    }

    if (active) {
      st.rafId = requestAnimationFrame(tick)
    } else {
      st.rafId = null
    }
  }

  st.rafId = requestAnimationFrame(tick)
}

export function findScrollParent(
  el: HTMLElement,
  axis: 'y' | 'x',
): HTMLElement | null {
  let p = el.parentElement
  while (p) {
    const style = getComputedStyle(p)
    const overflow = axis === 'y' ? style.overflowY : style.overflowX
    const scrollable =
      (overflow === 'auto' || overflow === 'scroll') &&
      (axis === 'y'
        ? p.scrollHeight > p.clientHeight + 1
        : p.scrollWidth > p.clientWidth + 1)
    if (scrollable) return p
    p = p.parentElement
  }
  return null
}

/**
 * Smoothly scroll the nearest vertical and/or horizontal scroll containers so
 * `el` sits comfortably in view. Uses live container rects + target offsets so
 * rapid D-pad holds never drift or overshoot.
 */
export function scrollElementIntoView(
  el: HTMLElement,
  opts: {
    mode?: 'start' | 'top' | 'nearest' | 'center'
    marginY?: number
    marginX?: number
    instant?: boolean
  } = {},
) {
  const mode = opts.mode ?? 'start'
  const vParent = findScrollParent(el, 'y')
  const hParent = findScrollParent(el, 'x')

  if (vParent) {
    if (mode === 'top') {
      animateScroll(vParent, { top: 0 }, { instant: opts.instant })
    } else {
      const pRect = vParent.getBoundingClientRect()
      const eRect = el.getBoundingClientRect()
      const elTopInContent = eRect.top - pRect.top + vParent.scrollTop
      const elBottomInContent = elTopInContent + eRect.height

      if (mode === 'center') {
        const target =
          elTopInContent - vParent.clientHeight / 2 + eRect.height / 2
        animateScroll(vParent, { top: target }, { instant: opts.instant })
      } else if (mode === 'start') {
        const padTop =
          parseFloat(getComputedStyle(vParent).scrollPaddingTop) || 0
        const target = elTopInContent - padTop
        animateScroll(vParent, { top: target }, { instant: opts.instant })
      } else {
        // 'nearest' with comfortable breathing margin so rows never kiss edges
        const st = states.get(vParent)
        const baseTop = st?.targetTop ?? vParent.scrollTop
        const padTop =
          parseFloat(getComputedStyle(vParent).scrollPaddingTop) || 0
        const marginTop = Math.max(opts.marginY ?? 36, padTop > 0 ? 24 : 36)
        const marginBottom = opts.marginY ?? 36

        if (elTopInContent - marginTop < baseTop) {
          animateScroll(
            vParent,
            { top: elTopInContent - marginTop },
            { instant: opts.instant },
          )
        } else if (
          elBottomInContent + marginBottom >
          baseTop + vParent.clientHeight
        ) {
          animateScroll(
            vParent,
            { top: elBottomInContent + marginBottom - vParent.clientHeight },
            { instant: opts.instant },
          )
        }
      }
    }
  }

  if (hParent && mode !== 'top') {
    // Left-aligned pivot flush with SafeX (scroll-padding-left: 48px),
    // matching Android TV's Rail rowPivot (parentFraction = 0.044f).
    const pRect = hParent.getBoundingClientRect()
    const eRect = el.getBoundingClientRect()
    const elLeftInContent = eRect.left - pRect.left + hParent.scrollLeft
    const padLeft =
      parseFloat(getComputedStyle(hParent).scrollPaddingLeft) || 48
    const targetLeft = elLeftInContent - padLeft
    animateScroll(hParent, { left: targetLeft }, { instant: opts.instant })
  }
}
