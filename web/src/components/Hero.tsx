import { useEffect, useState } from 'react'
import { IMG, type Media } from '../api/tmdb'

/** Cinematic hero that crossfades smoothly between featured titles. */
export function Hero({ media }: { media: Media | null }) {
  const [prevBackdrop, setPrevBackdrop] = useState<string | null>(null)
  const [currentBackdrop, setCurrentBackdrop] = useState<string | null>(null)
  const [currentLoaded, setCurrentLoaded] = useState(false)
  const [currentFailed, setCurrentFailed] = useState(false)

  useEffect(() => {
    const next = media?.backdropPath ? IMG.backdrop(media.backdropPath) : null
    if (next === currentBackdrop) return
    if (currentBackdrop && !currentFailed) setPrevBackdrop(currentBackdrop)
    else setPrevBackdrop(null)
    setCurrentBackdrop(next)
    setCurrentLoaded(false)
    setCurrentFailed(false)
  }, [media?.backdropPath, currentBackdrop, currentFailed])

  useEffect(() => {
    if ((!currentLoaded && !currentFailed) || !prevBackdrop) return
    const timer = setTimeout(() => setPrevBackdrop(null), 950)
    return () => clearTimeout(timer)
  }, [currentLoaded, currentFailed, prevBackdrop])

  if (!media) return <div className="hero hero--empty" />

  return (
    <div className="hero">
      {prevBackdrop && (
        <img
          src={prevBackdrop}
          alt=""
          className="hero__bg hero__bg--prev"
        />
      )}
      {currentBackdrop && !currentFailed && (
        <img
          key={currentBackdrop}
          src={currentBackdrop}
          alt=""
          className={`hero__bg hero__bg--next${currentLoaded ? ' is-loaded' : ''}`}
          onLoad={() => setCurrentLoaded(true)}
          onError={() => {
            setCurrentFailed(true)
            setPrevBackdrop(null)
          }}
        />
      )}
      <div className="hero__scrim" />
      <div key={`c-${media.id}`} className="hero__content">
        <h1 className="hero__title">{media.title}</h1>
        <div className="hero__facts">
          <span>{media.mediaType === 'tv' ? 'Series' : 'Movie'}</span>
          {media.year && <span>{media.year}</span>}
          <span>Rating {media.rating || '—'}</span>
        </div>
        <p className="hero__overview">{media.overview}</p>
      </div>
    </div>
  )
}
