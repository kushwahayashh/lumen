import { useEffect } from 'react'
import { Icon } from '@iconify/react'
import { useFocusable } from '../focus/FocusEngine'
import { IMG, type Media } from '../api/tmdb'
import { FadeImage } from '../components/FadeImage'

/**
 * Fullscreen movie/series details page backed solely by TMDB metadata.
 * Play and Watch Later are mock buttons for now.
 */
export function Details({ media }: { media: Media }) {
  const isTv = media.mediaType === 'tv'

  const play = useFocusable<HTMLButtonElement>({
    onSelect: () => {},
    scrollMode: 'top',
  })
  const watchLater = useFocusable<HTMLButtonElement>({
    onSelect: () => {},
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
            >
              <span className="topnav__pill-icon">
                <Icon icon="solar:bookmark-bold" width={18} height={18} />
              </span>
              <span>Watch Later</span>
            </button>
          </div>
        </div>
      </div>
    </div>
  )
}
