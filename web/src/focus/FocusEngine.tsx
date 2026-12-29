/**
 * Spatial D-pad focus engine.
 *
 * Every focusable element registers its DOM node here. On an arrow key we read
 * the live geometry of every registered node (getBoundingClientRect) and pick
 * the best candidate in the pressed direction using a distance + alignment cost.
 * This mirrors how a real TV focus engine (and Android TV Compose focus
 * traversal) reasons about focus, so the mental model carries over to `app/`.
 */
import {
  createContext,
  useContext,
  useCallback,
  useEffect,
  useImperativeHandle,
  useLayoutEffect,
  useRef,
  useState,
  type ReactNode,
  type RefObject,
} from 'react'
import {
  animateScroll,
  findScrollParent,
  scrollElementIntoView,
} from './smoothScroll'

export type Direction = 'up' | 'down' | 'left' | 'right'

/**
 * Imperative handle for reading/writing focus from outside the tree (e.g. the
 * App shell saving the focused card before opening Details and restoring it on
 * Back). `setFocus` is a no-op if the id isn't currently registered.
 */
export type FocusApi = {
  getFocusId: () => string | null
  setFocus: (id: string) => void
}

type FocusableEntry = {
  id: string
  element: HTMLElement
  onSelect?: () => void
  onFocus?: () => void
  isHeader?: boolean
  isCurrent?: boolean
  // 'top' scrolls the nearest scroll container fully to the top on focus (used
  // by hero action buttons so focusing them shows the whole hero instead of
  // lifting the button to the viewport top). 'nearest' scrolls only enough to
  // reveal the element (episode rows, so the hero stays visible). Default lifts
  // the element to the top (block:'start').
  scrollMode?: 'start' | 'top' | 'nearest'
  active: boolean
}

type FocusContextValue = {
  register: (entry: FocusableEntry) => void
  unregister: (id: string) => void
  focusId: string | null
  setFocus: (id: string) => void
  setActive: (id: string, active: boolean) => void
}

const FocusContext = createContext<FocusContextValue | null>(null)

function rectOf(el: HTMLElement) {
  const r = el.getBoundingClientRect()
  return {
    cx: r.left + r.width / 2,
    cy: r.top + r.height / 2,
    left: r.left,
    top: r.top,
    right: r.right,
    bottom: r.bottom,
    width: r.width,
    height: r.height,
  }
}

/**
 * Given the current focused element and a direction, score every other
 * focusable and return the id of the best next target (or null if none).
 */
function findNext(
  entries: Map<string, FocusableEntry>,
  currentId: string,
  dir: Direction,
): string | null {
  const current = entries.get(currentId)
  if (!current) return null
  const from = rectOf(current.element)

  let best: { id: string; cost: number } | null = null

  for (const entry of entries.values()) {
    if (entry.id === currentId) continue
    if (entry.isHeader) continue // header reached only via the explicit Up-from-hero path
    if (!entry.active) continue // skip elements behind a modal overlay
    const to = rectOf(entry.element)
    // Skip hidden nodes (display:none reports a zero rect) — e.g. the Home
    // cards sitting mounted-but-hidden behind the Details screen.
    if (to.width <= 0 && to.height <= 0) continue

    const dx = to.cx - from.cx
    const dy = to.cy - from.cy

    // Must lie in the pressed direction (with a small dead-zone tolerance).
    // Left/right only move within the same row (vertical ranges overlap), so
    // pressing past the last/first item just stops — no row jumping.
    const sameRow = to.top < from.bottom && to.bottom > from.top
    const inDirection =
      (dir === 'left' && dx < -1 && sameRow) ||
      (dir === 'right' && dx > 1 && sameRow) ||
      (dir === 'up' && dy < -1) ||
      (dir === 'down' && dy > 1)
    if (!inDirection) continue

    // Primary axis = travel distance in the pressed direction.
    // Cross axis = misalignment, weighted heavily so we prefer straight lines.
    const primary = dir === 'left' || dir === 'right' ? Math.abs(dx) : Math.abs(dy)
    const cross = dir === 'left' || dir === 'right' ? Math.abs(dy) : Math.abs(dx)
    const cost = primary + cross * 3

    if (!best || cost < best.cost) best = { id: entry.id, cost }
  }

  return best ? best.id : null
}

export function FocusProvider({
  children,
  onBack,
  apiRef,
}: {
  children: ReactNode
  onBack?: () => void
  apiRef?: RefObject<FocusApi | null>
}) {
  const entries = useRef<Map<string, FocusableEntry>>(new Map())
  const [focusId, setFocusId] = useState<string | null>(null)
  const focusIdRef = useRef<string | null>(null)
  focusIdRef.current = focusId
  const headerIdsRef = useRef<Set<string>>(new Set())

  const setFocus = useCallback((id: string) => {
    if (!entries.current.has(id)) return
    setFocusId(id)
    const entry = entries.current.get(id)
    if (!entry) return
    entry.onFocus?.()
    if (entry.isHeader) {
      // Focusing the top navbar smoothly returns the page to the top so the
      // unpinned navbar is always completely visible.
      const vParent = findScrollParent(entry.element, 'y')
      if (vParent) animateScroll(vParent, { top: 0 })
      return
    }
    scrollElementIntoView(entry.element, {
      mode: entry.scrollMode ?? 'start',
      marginY: 48,
    })
  }, [])

  // Expose an imperative handle so the App shell can snapshot the focused card
  // before opening Details and restore it on Back. getFocusId reads the live
  // ref so callers always see the current focus.
  useImperativeHandle(
    apiRef,
    () => ({ getFocusId: () => focusIdRef.current, setFocus }),
    [setFocus],
  )

  // First focusable in document order — where focus enters when nothing is
  // focused yet (e.g. the user presses Down while the hero is showing).
  const firstInDomOrder = useCallback((): FocusableEntry | null => {
    let first: FocusableEntry | null = null
    for (const e of entries.current.values()) {
      if (e.isHeader) continue // header isn't part of the content grid
      if (!e.active) continue
      // Skip hidden nodes (zero rect), e.g. Home cards behind Details.
      const r = rectOf(e.element)
      if (r.width <= 0 && r.height <= 0) continue
      if (
        !first ||
        e.element.compareDocumentPosition(first.element) &
          Node.DOCUMENT_POSITION_FOLLOWING
      ) {
        first = e
      }
    }
    return first
  }, [])

  const register = useCallback((entry: FocusableEntry) => {
    // No auto-seed: nothing is focused on load so the hero is fully visible.
    entries.current.set(entry.id, entry)
    if (entry.isHeader) headerIdsRef.current.add(entry.id)
  }, [])

  // Release focus (back to no selection) and scroll the content container to
  // the top so the hero shows fully — used when pressing Up from the top row.
  const releaseToTop = useCallback(() => {
    const cur = focusIdRef.current
    const el = cur ? entries.current.get(cur)?.element : null
    setFocusId(null)
    if (!el) return
    const vParent = findScrollParent(el, 'y')
    if (vParent) animateScroll(vParent, { top: 0 })
  }, [])

  const unregister = useCallback((id: string) => {
    entries.current.delete(id)
    headerIdsRef.current.delete(id)
  }, [])

  const setActive = useCallback((id: string, active: boolean) => {
    const entry = entries.current.get(id)
    if (entry) entry.active = active
  }, [])

  // Whether the active screen has a visible hero to release focus into. Home
  // (and Details) show one; Library/Search don't. When there's no hero, the
  // "release to top" step is skipped so Up/Down hop straight between the header
  // and the content instead of wasting a press on an empty release.
  const heroVisible = useCallback((): boolean => {
    const heroes = document.querySelectorAll('.hero, .details__hero')
    for (const el of heroes) {
      const r = (el as HTMLElement).getBoundingClientRect()
      if (r.width > 0 && r.height > 0 && r.bottom > 0 && r.top < window.innerHeight)
        return true
    }
    return false
  }, [])

  // Leftmost header in document order — where focus enters when pressing Up
  // from the hero.
  const firstHeader = useCallback((): FocusableEntry | null => {
    let first: FocusableEntry | null = null
    for (const id of headerIdsRef.current) {
      const e = entries.current.get(id)
      if (!e) continue
      // Skip hidden headers (zero rect), e.g. Home's header behind Details.
      const r = rectOf(e.element)
      if (r.width <= 0 && r.height <= 0) continue
      if (
        !first ||
        e.element.compareDocumentPosition(first.element) &
          Node.DOCUMENT_POSITION_FOLLOWING
      ) {
        first = e
      }
    }
    return first
  }, [])

  // Next header in the pressed horizontal direction, or null if none.
  const nextHeader = useCallback(
    (currentId: string, dir: 'left' | 'right'): string | null => {
      const cur = entries.current.get(currentId)
      if (!cur) return null
      const from = rectOf(cur.element)
      let best: { id: string; cost: number } | null = null
      for (const id of headerIdsRef.current) {
        if (id === currentId) continue
        const e = entries.current.get(id)
        if (!e) continue
        const to = rectOf(e.element)
        // Skip hidden headers (zero rect), e.g. Home's header sitting mounted
        // behind the Search screen.
        if (to.width <= 0 && to.height <= 0) continue
        const dx = to.cx - from.cx
        if (dir === 'left' ? dx >= -1 : dx <= 1) continue
        const cost = Math.abs(dx)
        if (!best || cost < best.cost) best = { id, cost }
      }
      return best?.id ?? null
    },
    [],
  )

  useEffect(() => {
    function onKeyDown(e: KeyboardEvent) {
      const dirMap: Record<string, Direction> = {
        ArrowUp: 'up',
        ArrowDown: 'down',
        ArrowLeft: 'left',
        ArrowRight: 'right',
      }

      if (e.key in dirMap) {
        const cur = focusIdRef.current
        const dir = dirMap[e.key]
        const curEntry = cur != null ? entries.current.get(cur) : null
        // Entry may be stale (leftover from a previous screen, now hidden
        // behind another screen with display:none — zero rect). Treat it as
        // no-focus so the first keypress on the new screen seeds correctly.
        const curAlive = curEntry != null && (() => {
          const r = curEntry.element.getBoundingClientRect()
          return r.width > 0 || r.height > 0
        })()

        e.preventDefault()

        // Header focused: left/right moves between headers. Down drops into the
        // hero when there is one; otherwise straight into the content grid.
        if (curAlive && headerIdsRef.current.has(cur!)) {
          if (dir === 'down') {
            if (heroVisible()) {
              releaseToTop()
            } else {
              const first = firstInDomOrder()
              if (first) setFocus(first.id)
            }
          } else if (dir === 'left' || dir === 'right') {
            const next = nextHeader(cur!, dir)
            if (next) setFocus(next)
          }
          return
        }
        // Nothing focused yet (or stale). Up reaches the first header. On a
        // screen with a hero, Left/Right cycles the hero instead of grabbing
        // the first card; Down enters the content grid.
        if (!curAlive) {
          if (dir === 'up') {
            const first = firstHeader()
            if (first) setFocus(first.id)
            return
          }
          if ((dir === 'left' || dir === 'right') && heroVisible()) {
            window.dispatchEvent(
              new CustomEvent('lumen:hero-step', {
                detail: dir === 'right' ? 1 : -1,
              }),
            )
            return
          }
          const first = firstInDomOrder()
          if (first) setFocus(first.id)
          return
        }
        const next = findNext(entries.current, cur!, dir)
        if (next) {
          setFocus(next)
        } else if (dir === 'up') {
          // Nothing above the top row. With a hero, release focus up to reveal
          // it (a second Up then reaches the header). Without one, jump straight
          // to the header so it's a single press.
          if (heroVisible()) {
            releaseToTop()
          } else {
            const first = firstHeader()
            if (first) setFocus(first.id)
          }
        }
        return
      }

      const curEntry =
        focusIdRef.current != null
          ? entries.current.get(focusIdRef.current)
          : null
      const curAlive =
        curEntry != null &&
        curEntry.active &&
        (() => {
          const r = curEntry.element.getBoundingClientRect()
          return r.width > 0 || r.height > 0
        })()

      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault()
        if (curAlive) {
          curEntry.onSelect?.()
        } else if (heroVisible()) {
          window.dispatchEvent(new CustomEvent('lumen:hero-select'))
        }
        return
      }

      if (e.key === 'Escape' || e.key === 'Backspace') {
        e.preventDefault()
        onBack?.()
      }
    }

    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [
    setFocus,
    onBack,
    firstInDomOrder,
    releaseToTop,
    firstHeader,
    nextHeader,
    heroVisible,
  ])

  return (
    <FocusContext.Provider value={{ register, unregister, focusId, setFocus, setActive }}>
      {children}
    </FocusContext.Provider>
  )
}

let idCounter = 0

/**
 * Register a focusable node. Returns a ref to attach and whether it is focused.
 */
export function useFocusable<T extends HTMLElement = HTMLElement>(opts?: {
  onSelect?: () => void
  onFocus?: () => void
  isHeader?: boolean
  isCurrent?: boolean
  scrollMode?: 'start' | 'top' | 'nearest'
  active?: boolean
}) {
  const ctx = useContext(FocusContext)
  if (!ctx) throw new Error('useFocusable must be used within a FocusProvider')

  const idRef = useRef<string>('')
  if (!idRef.current) idRef.current = `f${idCounter++}`
  const id = idRef.current

  const ref = useRef<T | null>(null)
  const optsRef = useRef(opts)
  optsRef.current = opts

  // Keep stable refs to context methods so the layout effect doesn't re-run
  // on every focus change (which would unregister + re-register every
  // focusable element, creating a window where entries vanish).
  const registerRef = useRef(ctx.register)
  registerRef.current = ctx.register
  const unregisterRef = useRef(ctx.unregister)
  unregisterRef.current = ctx.unregister
  const setActiveRef = useRef(ctx.setActive)
  setActiveRef.current = ctx.setActive

  useLayoutEffect(() => {
    const el = ref.current
    if (!el) return
    registerRef.current({
      id,
      element: el,
      onSelect: () => optsRef.current?.onSelect?.(),
      onFocus: () => optsRef.current?.onFocus?.(),
      isHeader: optsRef.current?.isHeader,
      isCurrent: optsRef.current?.isCurrent,
      scrollMode: optsRef.current?.scrollMode,
      active: optsRef.current?.active !== false,
    })
    return () => unregisterRef.current(id)
  }, [id])

  // Sync `active` changes without re-registering (keeps element ref stable).
  useEffect(() => {
    setActiveRef.current(id, opts?.active !== false)
  }, [id, opts?.active])

  return {
    ref: ref as React.RefObject<T>,
    focused: ctx.focusId === id,
    focusSelf: () => ctx.setFocus(id),
  }
}
