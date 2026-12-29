import { useCallback, useEffect, useRef, useState } from 'react'
import { Icon } from '@iconify/react'
import type { LibraryFile } from '../api/library'
import { animateScroll, cancelScroll } from '../focus/smoothScroll'
import { Spinner } from './Spinner'

const SINGLE_SKIP_SECONDS = 10
const HOLD_SEEK_INTERVAL_MS = 110
const MENU_REPEAT_INTERVAL_MS = 110
const STREAK_WINDOW_MS = 650
const TOAST_HIDE_MS = 850
const OSD_HIDE_MS = 3500

type PlayerFocus = 'seek' | 'subtitles' | 'audio'
type MenuKind = 'subtitles' | 'audio' | null

type TrackOption = {
  id: string
  label: string
  meta?: string
}

const SUBTITLE_TRACKS: TrackOption[] = [
  { id: 'off', label: 'Off' },
  { id: 'en', label: 'English', meta: 'SRT · Default' },
  { id: 'en-sdh', label: 'English (SDH)', meta: 'SRT' },
  { id: 'en-forced', label: 'English (Forced)', meta: 'PGS' },
  { id: 'hi', label: 'Hindi', meta: 'SRT' },
  { id: 'es', label: 'Spanish (Latin America)', meta: 'SRT' },
  { id: 'es-es', label: 'Spanish (Spain)', meta: 'SRT' },
  { id: 'fr', label: 'French', meta: 'SRT' },
  { id: 'de', label: 'German', meta: 'SRT' },
  { id: 'it', label: 'Italian', meta: 'SRT' },
  { id: 'pt-br', label: 'Portuguese (Brazil)', meta: 'SRT' },
  { id: 'pt-pt', label: 'Portuguese (Portugal)', meta: 'SRT' },
  { id: 'ja', label: 'Japanese', meta: 'ASS' },
  { id: 'ko', label: 'Korean', meta: 'SRT' },
  { id: 'zh-hans', label: 'Chinese (Simplified)', meta: 'ASS' },
  { id: 'zh-hant', label: 'Chinese (Traditional)', meta: 'ASS' },
  { id: 'ar', label: 'Arabic', meta: 'SRT' },
  { id: 'ru', label: 'Russian', meta: 'SRT' },
  { id: 'tr', label: 'Turkish', meta: 'SRT' },
  { id: 'nl', label: 'Dutch', meta: 'SRT' },
  { id: 'pl', label: 'Polish', meta: 'SRT' },
]

const AUDIO_TRACKS: TrackOption[] = [
  { id: 'off', label: 'Off' },
  { id: 'en-atmos', label: 'English', meta: 'EAC3 5.1 · Atmos' },
  { id: 'hi-ddp', label: 'Hindi', meta: 'DDP 5.1' },
  { id: 'en-comm', label: 'Director Commentary', meta: 'AAC 2.0' },
]

const MOCK_CAPTIONS: Record<string, string[][]> = {
  en: [
    ['Every signal leaves a trace if you know where to listen.'],
    ['We thought the line had gone dead years ago,', 'but something just answered back.'],
    ['Stay on this frequency until the storm passes.'],
    ['Wait — do you hear that?'],
  ],
  'en-sdh': [
    ['[low wind howling]'],
    ['[radio static crackles]', 'We thought the line had gone dead years ago.'],
    ['[distant thunder rumbles]', 'Stay on this frequency until the storm passes.'],
    ['[chime rings softly]', 'Wait — do you hear that?'],
  ],
  'en-forced': [['[on screen] SECTOR 04 — SIGNAL LOCKED']],
  hi: [
    ['अगर आप सुनना जानते हैं, तो हर सिग्नल एक निशान छोड़ता है।'],
    ['हमें लगा था कि यह लाइन सालों पहले बंद हो गई थी,'],
    ['तूफ़ान गुज़रने तक इसी फ़्रीक्वेंसी पर बने रहें।'],
  ],
  es: [
    ['Cada señal deja un rastro si sabes dónde escuchar.'],
    ['Pensábamos que la línea había muerto hace años,'],
    ['Mantente en esta frecuencia hasta que pase la tormenta.'],
  ],
}

function getMockCaption(subId: string, timeSec: number): string[] | null {
  if (subId === 'off') return null
  const cues = MOCK_CAPTIONS[subId] ?? MOCK_CAPTIONS.en
  return cues[Math.floor(Math.max(0, timeSec) / 4) % cues.length]
}

function formatTime(sec: number): string {
  const total = Math.max(0, Math.floor(sec))
  const h = Math.floor(total / 3600)
  const m = Math.floor((total % 3600) / 60)
  const s = total % 60
  const mm = String(m).padStart(2, '0')
  const ss = String(s).padStart(2, '0')
  return h > 0 ? `${h}:${mm}:${ss}` : `${mm}:${ss}`
}

function prettyTitle(name: string): string {
  return name.replace(/\.[^.]+$/, '')
}

/** Acceleration curve used ONLY while holding Left/Right (`e.repeat`). */
function holdStepForCount(holdCount: number): number {
  if (holdCount >= 12) return 60
  if (holdCount >= 7) return 30
  if (holdCount >= 3) return 20
  return SINGLE_SKIP_SECONDS
}

function formatSkipLabel(totalDelta: number): string {
  const sign = totalDelta >= 0 ? '+' : '-'
  const abs = Math.round(Math.abs(totalDelta))
  if (abs >= 60 && abs % 60 === 0) return `${sign}${abs / 60}m`
  if (abs >= 60) {
    const m = Math.floor(abs / 60)
    const s = abs % 60
    return `${sign}${m}m ${s}s`
  }
  return `${sign}${abs}s`
}

/**
 * UI-only fullscreen Video Player styled in Lumen's frosted-pill language,
 * with TV-native remote controls, hold-only accelerated seeking, and
 * Subtitles / Audio track menus.
 */
export function VideoPlayer({
  file,
  onClose,
}: {
  file: LibraryFile
  onClose: () => void
}) {
  const duration = file.duration && file.duration > 0 ? file.duration : 5400
  const hideTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const toastTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const bufferStartTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const bufferEndTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const seekStateRef = useRef({
    dir: 0,
    holdCount: 0,
    total: 0,
    lastAt: 0,
    lastHoldAt: 0,
  })
  const menuListRef = useRef<HTMLDivElement | null>(null)
  const menuItemRefs = useRef<(HTMLButtonElement | null)[]>([])
  const menuJustOpenedRef = useRef(false)
  const lastMenuKeyRef = useRef(0)
  const lastPointerRef = useRef<{ x: number; y: number }>({ x: -1, y: -1 })

  const [isPlaying, setIsPlaying] = useState(true)
  const [isBuffering, setIsBuffering] = useState(true)
  const [currentTime, setCurrentTime] = useState(() =>
    Math.floor(duration * 0.14),
  )
  const [osdVisible, setOsdVisible] = useState(true)
  const [focused, setFocused] = useState<PlayerFocus>('seek')
  const [toastLabel, setToastLabel] = useState('')
  const [toastVisible, setToastVisible] = useState(false)

  const [openMenu, setOpenMenu] = useState<MenuKind>(null)
  const [menuIndex, setMenuIndex] = useState(0)
  const [menuFade, setMenuFade] = useState({ top: false, bottom: false })
  const [activeSubId, setActiveSubId] = useState('en')
  const [activeAudioId, setActiveAudioId] = useState('en-atmos')

  const currentTimeRef = useRef(currentTime)
  currentTimeRef.current = currentTime
  const osdVisibleRef = useRef(osdVisible)
  osdVisibleRef.current = osdVisible
  const focusedRef = useRef(focused)
  focusedRef.current = focused
  const openMenuRef = useRef(openMenu)
  openMenuRef.current = openMenu
  const menuIndexRef = useRef(menuIndex)
  menuIndexRef.current = menuIndex

  const activeTracks =
    openMenu === 'subtitles'
      ? SUBTITLE_TRACKS
      : openMenu === 'audio'
        ? AUDIO_TRACKS
        : []

  const showToast = useCallback((label: string) => {
    setToastLabel(label)
    setToastVisible(true)
    if (toastTimerRef.current) clearTimeout(toastTimerRef.current)
    toastTimerRef.current = setTimeout(() => {
      setToastVisible(false)
    }, TOAST_HIDE_MS)
  }, [])

  /** Simulate realistic stream re-buffering after a seek or scrub settles. */
  const triggerBuffer = useCallback((delayMs = 260, durationMs = 750) => {
    if (bufferStartTimerRef.current) clearTimeout(bufferStartTimerRef.current)
    if (bufferEndTimerRef.current) clearTimeout(bufferEndTimerRef.current)

    const start = () => {
      setIsBuffering(true)
      bufferEndTimerRef.current = setTimeout(() => {
        setIsBuffering(false)
      }, durationMs)
    }

    if (delayMs <= 0) start()
    else bufferStartTimerRef.current = setTimeout(start, delayMs)
  }, [])

  const revealOsd = useCallback(() => {
    setOsdVisible(true)
    if (hideTimerRef.current) clearTimeout(hideTimerRef.current)
    if (openMenuRef.current) return
    hideTimerRef.current = setTimeout(() => {
      if (!openMenuRef.current) setOsdVisible(false)
    }, OSD_HIDE_MS)
  }, [])

  const openTrackMenu = useCallback(
    (kind: 'subtitles' | 'audio') => {
      if (hideTimerRef.current) clearTimeout(hideTimerRef.current)
      setOsdVisible(true)
      const list = kind === 'subtitles' ? SUBTITLE_TRACKS : AUDIO_TRACKS
      const selectedId = kind === 'subtitles' ? activeSubId : activeAudioId
      const idx = Math.max(0, list.findIndex((t) => t.id === selectedId))
      setMenuIndex(idx)
      setFocused(kind)
      menuJustOpenedRef.current = true
      setOpenMenu(kind)
    },
    [activeSubId, activeAudioId],
  )

  const closeTrackMenu = useCallback(() => {
    if (menuListRef.current) cancelScroll(menuListRef.current)
    setOpenMenu(null)
    openMenuRef.current = null
    revealOsd()
  }, [revealOsd])

  const selectTrack = useCallback(
    (kind: 'subtitles' | 'audio', track: TrackOption) => {
      if (menuListRef.current) cancelScroll(menuListRef.current)
      if (kind === 'subtitles') {
        setActiveSubId(track.id)
        showToast(`Subtitles: ${track.label}`)
      } else {
        setActiveAudioId(track.id)
        showToast(`Audio: ${track.label}`)
      }
      setOpenMenu(null)
      openMenuRef.current = null
      revealOsd()
    },
    [showToast, revealOsd],
  )

  const togglePlay = useCallback(() => {
    setIsPlaying((prev) => {
      const next = !prev
      showToast(next ? 'Play' : 'Paused')
      return next
    })
    revealOsd()
  }, [revealOsd, showToast])

  /**
   * Single taps always jump a fixed 10s.
   * Holding Left/Right (`isRepeat === true`) throttles to a smooth cadence and
   * accelerates step size (10s → 20s → 30s → 60s), clamping cleanly to bounds.
   */
  const seekStep = useCallback(
    (dir: 1 | -1, isRepeat: boolean, keepOsdOpen: boolean) => {
      const now = performance.now()
      const state = seekStateRef.current

      if (isRepeat && now - state.lastHoldAt < HOLD_SEEK_INTERVAL_MS) {
        return
      }

      const continuing =
        state.dir === dir && now - state.lastAt <= STREAK_WINDOW_MS

      if (!continuing) {
        state.dir = dir
        state.holdCount = 0
        state.total = 0
      }

      let step = SINGLE_SKIP_SECONDS
      if (isRepeat) {
        state.holdCount += 1
        state.lastHoldAt = now
        step = holdStepForCount(state.holdCount)
      } else {
        // Explicit single tap resets hold acceleration so rapid taps stay 10s.
        state.holdCount = 0
      }
      state.lastAt = now

      const prevTime = currentTimeRef.current
      const nextTime = Math.min(duration, Math.max(0, prevTime + dir * step))
      const actualDelta = nextTime - prevTime

      if (actualDelta !== 0) {
        currentTimeRef.current = nextTime
        setCurrentTime(nextTime)
        state.total += actualDelta
      }

      if (state.total !== 0) {
        showToast(formatSkipLabel(state.total))
        triggerBuffer(320, 750)
      } else {
        showToast(dir > 0 ? 'End' : 'Start')
      }

      if (keepOsdOpen) revealOsd()
    },
    [duration, revealOsd, showToast, triggerBuffer],
  )

  // Mock playback clock (pauses while buffering).
  useEffect(() => {
    if (!isPlaying || isBuffering) return
    const id = setInterval(() => {
      setCurrentTime((prev) => (prev + 1 >= duration ? 0 : prev + 1))
    }, 1000)
    return () => clearInterval(id)
  }, [isPlaying, isBuffering, duration])

  const updateMenuFade = useCallback(() => {
    const list = menuListRef.current
    if (!list) return
    const top = list.scrollTop > 4
    const bottom = list.scrollTop + list.clientHeight < list.scrollHeight - 4
    setMenuFade((prev) =>
      prev.top === top && prev.bottom === bottom ? prev : { top, bottom },
    )
  }, [])

  // Continuous 60/120fps scroll keeping the focused track centered inside the modal.
  useEffect(() => {
    if (!openMenu) return
    const list = menuListRef.current
    const el = menuItemRefs.current[menuIndex]
    if (!list || !el) return

    const target = el.offsetTop - list.clientHeight / 2 + el.offsetHeight / 2

    if (menuJustOpenedRef.current) {
      menuJustOpenedRef.current = false
      animateScroll(list, { top: target }, { instant: true })
      updateMenuFade()
      return
    }

    animateScroll(list, { top: target }, { speed: 16 })
    requestAnimationFrame(updateMenuFade)
  }, [openMenu, menuIndex, updateMenuFade])

  // Brief initial load buffer + auto-hide timer on mount; clean up on unmount.
  useEffect(() => {
    revealOsd()
    triggerBuffer(0, 550)
    return () => {
      if (hideTimerRef.current) clearTimeout(hideTimerRef.current)
      if (toastTimerRef.current) clearTimeout(toastTimerRef.current)
      if (bufferStartTimerRef.current) clearTimeout(bufferStartTimerRef.current)
      if (bufferEndTimerRef.current) clearTimeout(bufferEndTimerRef.current)
      if (menuListRef.current) cancelScroll(menuListRef.current)
    }
  }, [revealOsd, triggerBuffer])

  // Capture keyboard/D-pad events while the player is open.
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const menu = openMenuRef.current

      if (menu) {
        const list = menu === 'subtitles' ? SUBTITLE_TRACKS : AUDIO_TRACKS
        if (e.key === 'Escape' || e.key === 'Backspace') {
          e.preventDefault()
          e.stopPropagation()
          closeTrackMenu()
          return
        }
        if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
          e.preventDefault()
          e.stopPropagation()
          const now = performance.now()
          if (e.repeat && now - lastMenuKeyRef.current < MENU_REPEAT_INTERVAL_MS) {
            return
          }
          lastMenuKeyRef.current = now
          setMenuIndex((prev) =>
            e.key === 'ArrowDown'
              ? Math.min(list.length - 1, prev + 1)
              : Math.max(0, prev - 1),
          )
          return
        }
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault()
          e.stopPropagation()
          const chosen = list[menuIndexRef.current]
          if (chosen) selectTrack(menu, chosen)
          return
        }
        if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
          e.preventDefault()
          e.stopPropagation()
          return
        }
        return
      }

      if (e.key === 'Escape' || e.key === 'Backspace') {
        e.preventDefault()
        e.stopPropagation()
        // 3-step TV Back hierarchy: menu → hide OSD controls → close player.
        if (osdVisibleRef.current) {
          if (hideTimerRef.current) clearTimeout(hideTimerRef.current)
          setOsdVisible(false)
        } else {
          onClose()
        }
        return
      }

      const isNav =
        e.key === 'ArrowLeft' ||
        e.key === 'ArrowRight' ||
        e.key === 'ArrowUp' ||
        e.key === 'ArrowDown' ||
        e.key === 'Enter' ||
        e.key === ' '

      if (!isNav) return

      e.preventDefault()
      e.stopPropagation()

      // Controls hidden: TV-native remote behavior.
      // Left/Right seeks silently (toast only, controls stay hidden).
      // Enter/Space (OK) toggles play/pause and reveals controls (auto-hides).
      // Up/Down wakes the controls cleanly.
      if (!osdVisibleRef.current) {
        if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
          seekStep(e.key === 'ArrowRight' ? 1 : -1, e.repeat, false)
        } else if (e.key === 'Enter' || e.key === ' ') {
          if (e.repeat) return
          setFocused('seek')
          togglePlay()
        } else if (e.key === 'ArrowUp') {
          setFocused('subtitles')
          revealOsd()
        } else if (e.key === 'ArrowDown') {
          setFocused('seek')
          revealOsd()
        }
        return
      }

      const cur = focusedRef.current

      if (e.key === 'ArrowUp') {
        if (cur === 'seek') setFocused('subtitles')
        revealOsd()
        return
      }

      if (e.key === 'ArrowDown') {
        if (cur === 'subtitles' || cur === 'audio') {
          setFocused('seek')
          revealOsd()
        } else {
          if (hideTimerRef.current) clearTimeout(hideTimerRef.current)
          setOsdVisible(false)
        }
        return
      }

      if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
        if (cur === 'seek') {
          seekStep(e.key === 'ArrowRight' ? 1 : -1, e.repeat, true)
        } else {
          setFocused(e.key === 'ArrowRight' ? 'audio' : 'subtitles')
          revealOsd()
        }
        return
      }

      if (e.key === 'Enter' || e.key === ' ') {
        if (e.repeat) return
        if (cur === 'subtitles') {
          openTrackMenu('subtitles')
        } else if (cur === 'audio') {
          openTrackMenu('audio')
        } else {
          togglePlay()
        }
      }
    }

    window.addEventListener('keydown', onKeyDown, true)
    return () => window.removeEventListener('keydown', onKeyDown, true)
  }, [
    onClose,
    togglePlay,
    seekStep,
    openTrackMenu,
    closeTrackMenu,
    selectTrack,
    revealOsd,
  ])

  const handleScrub = (e: React.MouseEvent<HTMLDivElement>) => {
    const rect = e.currentTarget.getBoundingClientRect()
    const ratio = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width))
    const nextTime = ratio * duration
    currentTimeRef.current = nextTime
    setCurrentTime(nextTime)
    setFocused('seek')
    triggerBuffer(0, 750)
    revealOsd()
  }

  const pct = duration > 0 ? (currentTime / duration) * 100 : 0
  const remaining = Math.max(0, duration - currentTime)
  const captionLines = getMockCaption(activeSubId, currentTime)

  return (
    <div
      className={`player${!osdVisible && !openMenu ? ' player--idle' : ''}`}
      onMouseMove={revealOsd}
      onClick={() => {
        if (!openMenu) togglePlay()
      }}
    >
      {/* Mock cinema canvas */}
      <div className="player__canvas" aria-hidden>
        <img
          src="https://image.tmdb.org/t/p/original/9y9o686DsQg0KzPtERzcW7Cf8IE.jpg"
          alt=""
          className="player__bg-img"
        />
      </div>

      {captionLines && (
        <div className="player__caption" aria-live="off">
          {captionLines.map((line, i) => (
            <div key={i} className="player__caption-line">
              {line}
            </div>
          ))}
        </div>
      )}

      <div
        className={`player__loader${isBuffering ? ' is-visible' : ''}`}
        aria-hidden={!isBuffering}
      >
        <Spinner size={38} />
      </div>

      <div
        className={`player__flash${toastVisible ? ' is-visible' : ''}`}
        aria-live="polite"
      >
        {toastLabel}
      </div>

      <div
        className={`player__osd${!osdVisible && !openMenu ? ' is-hidden' : ''}`}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="player__top">
          <div className="player__heading">
            <h1 className="player__title">{prettyTitle(file.name)}</h1>
          </div>
        </div>

        <div className="player__bottom">
          <div className="player__controls">
            <div className="player__group">
              <button
                type="button"
                className={`player__pill-icon-btn${
                  focused === 'subtitles' || openMenu === 'subtitles'
                    ? ' is-focused'
                    : ''
                }`}
                onMouseEnter={() => setFocused('subtitles')}
                onClick={() => openTrackMenu('subtitles')}
                aria-label="Subtitles"
              >
                <Icon icon="solar:subtitles-bold" width={30} height={30} />
              </button>

              <button
                type="button"
                className={`player__pill-icon-btn${
                  focused === 'audio' || openMenu === 'audio' ? ' is-focused' : ''
                }`}
                onMouseEnter={() => setFocused('audio')}
                onClick={() => openTrackMenu('audio')}
                aria-label="Audio"
              >
                <Icon icon="solar:music-note-3-bold" width={30} height={30} />
              </button>
            </div>
          </div>

          <div className="player__scrub">
            <div
              className={`player__timeline${
                focused === 'seek' && !openMenu ? ' is-focused' : ''
              }`}
              onClick={handleScrub}
              onMouseEnter={() => setFocused('seek')}
            >
              <div className="player__track">
                <div className="player__fill" style={{ width: `${pct}%` }} />
              </div>
            </div>
            <div className="player__times">
              <span>{formatTime(currentTime)}</span>
              <span>-{formatTime(remaining)}</span>
            </div>
          </div>
        </div>
      </div>

      {openMenu && (
        <div
          className="player__menu-backdrop"
          onClick={(e) => {
            e.stopPropagation()
            closeTrackMenu()
          }}
        >
          <div
            className="player__menu"
            role="dialog"
            aria-label={openMenu === 'subtitles' ? 'Subtitles' : 'Audio track'}
            onClick={(e) => e.stopPropagation()}
          >
            <h2 className="player__menu-title">
              {openMenu === 'subtitles' ? 'Subtitles' : 'Audio'}
            </h2>
            <div
              className={`player__menu-list${
                menuFade.top ? ' has-fade-top' : ''
              }${menuFade.bottom ? ' has-fade-bottom' : ''}`}
              ref={menuListRef}
              onScroll={updateMenuFade}
            >
              {activeTracks.map((track, idx) => {
                const isSelected =
                  (openMenu === 'subtitles' ? activeSubId : activeAudioId) ===
                  track.id
                const isFocused = idx === menuIndex
                return (
                  <button
                    key={track.id}
                    ref={(el) => {
                      menuItemRefs.current[idx] = el
                    }}
                    type="button"
                    className={`player__menu-item${
                      isFocused ? ' is-focused' : ''
                    }${isSelected ? ' is-selected' : ''}`}
                    onMouseMove={(e) => {
                      const prev = lastPointerRef.current
                      if (
                        Math.abs(e.clientX - prev.x) > 3 ||
                        Math.abs(e.clientY - prev.y) > 3
                      ) {
                        lastPointerRef.current = { x: e.clientX, y: e.clientY }
                        setMenuIndex(idx)
                      }
                    }}
                    onClick={() => selectTrack(openMenu, track)}
                  >
                    <span className="player__menu-label">
                      <span className="player__menu-check" aria-hidden>
                        {isSelected ? '✓' : ''}
                      </span>
                      <span>{track.label}</span>
                    </span>
                    {track.meta && (
                      <span className="player__menu-meta">{track.meta}</span>
                    )}
                  </button>
                )
              })}
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
