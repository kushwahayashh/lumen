import { useEffect, useRef, useState } from 'react'
import { Icon } from '@iconify/react'
import { useFocusable } from '../focus/FocusEngine'
import { IMG, type Media } from '../api/tmdb'
import { FadeImage } from '../components/FadeImage'

const WATCH_LATER_STORAGE_KEY = 'lumen_watch_later'

function readWatchLater(): Set<string> {
  try {
    const raw = localStorage.getItem(WATCH_LATER_STORAGE_KEY)
    const arr = raw ? JSON.parse(raw) : []
    return new Set(Array.isArray(arr) ? arr : [])
  } catch {
    return new Set()
  }
}

function toggleWatchLater(mediaType: string, id: number): boolean {
  const key = `${mediaType}:${id}`
  const set = readWatchLater()
  let next: boolean
  if (set.has(key)) {
    set.delete(key)
    next = false
  } else {
    set.add(key)
    next = true
  }
  try {
    localStorage.setItem(WATCH_LATER_STORAGE_KEY, JSON.stringify([...set]))
  } catch {
    // Ignore storage quota errors in private browsing.
  }
  return next
}

/**
 * Fullscreen movie/series details page backed by TMDB metadata.
 */
export function Details({ media }: { media: Media }) {
  const isTv = media.mediaType === 'tv'
  const [saved, setSaved] = useState(() =>
    readWatchLater().has(`${media.mediaType}:${media.id}`),
  )
  const [toastLabel, setToastLabel] = useState('')
  const [toastVisible, setToastVisible] = useState(false)
  const toastTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

  useEffect(() => {
    setSaved(readWatchLater().has(`${media.mediaType}:${media.id}`))
  }, [media.mediaType, media.id])

  useEffect(() => {
    return () => {
      if (toastTimerRef.current) clearTimeout(toastTimerRef.current)
    }
  }, [])

  const showToast = (label: string) => {
    setToastLabel(label)
    setToastVisible(true)
    if (toastTimerRef.current) clearTimeout(toastTimerRef.current)
    toastTimerRef.current = setTimeout(() => setToastVisible(false), 1400)
  }

  const handlePlay = () => {
    showToast('Open from Library to play')
  }

  const handleWatchLater = () => {
    const next = toggleWatchLater(media.mediaType, media.id)
    setSaved(next)
    showToast(next ? 'Added to Watch Later' : 'Removed from Watch Later')
  }

  const play = useFocusable<HTMLButtonElement>({
    onSelect: handlePlay,
    scrollMode: 'top',
  })
  const watchLater = useFocusable<HTMLButtonElement>({
    onSelect: handleWatchLater,
    scrollMode: 'top',
  })

  // Seed focus on Play once, on mount.
  useEffect(() => {
    play.focusSelf()
  }, [])

  return (
    <div className="details">
      <div className="details__hero">
        {media.backdropPath && (
          <FadeImage
            key={media.id}
            className="details__bg"
            src={IMG.backdrop(media.backdropPath)}
            alt=""
          />
        )}
        <div className="details__scrim" />
        <div key={`c-${media.id}`} className="details__content">
          <h1 className="details__title">{media.title}</h1>
          <div className="details__facts">
            <span>{isTv ? 'Series' : 'Movie'}</span>
            {media.year && <span>{media.year}</span>}
            <span>Rating {media.rating || '—'}</span>
          </div>
          <p className="details__overview">{media.overview}</p>
          <div className="details__actions">
            <button
              ref={play.ref}
              className={`topnav__pill${play.focused ? ' topnav__pill--focused' : ''}`}
              type="button"
              onClick={handlePlay}
            >
              <span className="topnav__pill-icon">
                <Icon icon="solar:play-bold" width={18} height={18} />
              </span>
              <span>Play</span>
            </button>
            <button
              ref={watchLater.ref}
              className={`topnav__pill${watchLater.focused ? ' topnav__pill--focused' : ''}`}
              type="button"
              onClick={handleWatchLater}
            >
              <span className="topnav__pill-icon">
                <Icon icon="solar:bookmark-bold" width={18} height={18} />
              </span>
              <span>{saved ? 'Saved' : 'Watch Later'}</span>
            </button>
          </div>
        </div>
        <div
          className={`details__toast${toastVisible ? ' is-visible' : ''}`}
          aria-live="polite"
        >
          {toastLabel}
        </div>
      </div>
    </div>
  )
}
