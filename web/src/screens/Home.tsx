import { useEffect, useRef, useState } from 'react'
import { fetchHomeRails, IMG, type Media, type Rail as RailData } from '../api/tmdb'
import { Hero } from '../components/Hero'
import { Rail } from '../components/Rail'
import { TopNav } from '../components/TopNav'
import { useFocusable } from '../focus/FocusEngine'

const HERO_ROTATE_MS = 10000
const SKELETON_POSTERS = Array.from({ length: 8 })
const SKELETON_RAILS = [0, 1]

export function Home({
  visible,
  onSelect,
  onOpenLibrary,
  onOpenSettings,
}: {
  visible: boolean
  onSelect: (m: Media) => void
  onOpenLibrary: () => void
  onOpenSettings: () => void
}) {
  const [rails, setRails] = useState<RailData[]>([])
  const [featured, setFeatured] = useState<Media[]>([])
  const [heroIndex, setHeroIndex] = useState(0)
  const [status, setStatus] = useState<'loading' | 'ready' | 'error'>('loading')
  const [retryKey, setRetryKey] = useState(0)

  useEffect(() => {
    let alive = true
    setStatus('loading')
    fetchHomeRails()
      .then((data) => {
        if (!alive) return
        setRails(data)
        // Feature the trending items that actually have a backdrop to show.
        setFeatured(
          (data[0]?.items ?? []).filter((m) => m.backdropPath).slice(0, 10),
        )
        setHeroIndex(0)
        setStatus('ready')
      })
      .catch((err) => {
        console.error(err)
        if (alive) setStatus('error')
      })
    return () => {
      alive = false
    }
  }, [retryKey])

  // Hero cycles on its own only while Home is visible (pauses behind Library/Details/Player).
  useEffect(() => {
    if (!visible || featured.length < 2) return
    const timer = setInterval(() => {
      setHeroIndex((i) => (i + 1) % featured.length)
    }, HERO_ROTATE_MS)
    return () => clearInterval(timer)
  }, [visible, featured, heroIndex])

  // Prefetch adjacent hero backdrops for instant Left/Right crossfades (matches Android TV).
  useEffect(() => {
    if (featured.length < 2) return
    const nextIdx = (heroIndex + 1) % featured.length
    const prevIdx = (heroIndex - 1 + featured.length) % featured.length
    for (const idx of [nextIdx, prevIdx]) {
      const path = featured[idx]?.backdropPath
      if (path) {
        const img = new Image()
        img.src = IMG.backdrop(path)
      }
    }
  }, [featured, heroIndex])

  // Allow Left/Right D-pad to cycle hero slides & Enter/OK to open Details when Hero is focused.
  useEffect(() => {
    if (!visible || featured.length === 0) return
    const onHeroStep = (e: Event) => {
      if (featured.length < 2) return
      const delta = (e as CustomEvent<number>).detail
      setHeroIndex((i) => (i + delta + featured.length) % featured.length)
    }
    const onHeroSelect = () => {
      const current = featured[heroIndex]
      if (current) onSelect(current)
    }
    window.addEventListener('lumen:hero-step', onHeroStep)
    window.addEventListener('lumen:hero-select', onHeroSelect)
    return () => {
      window.removeEventListener('lumen:hero-step', onHeroStep)
      window.removeEventListener('lumen:hero-select', onHeroSelect)
    }
  }, [visible, featured, heroIndex, onSelect])

  if (status === 'loading') {
    return (
      <div className="home" aria-busy="true" aria-label="Loading">
        <TopNav
          current="home"
          onGoHome={() => {}}
          onOpenLibrary={onOpenLibrary}
          onOpenSettings={onOpenSettings}
        />
        <div className="home-skel__hero">
          <div className="home-skel__hero-text">
            <div className="skeleton home-skel__title" />
            <div className="skeleton home-skel__line" />
          </div>
        </div>
        <div className="home__rails">
          {SKELETON_RAILS.map((r) => (
            <div key={r}>
              <div className="skeleton home-skel__rail-title" />
              <div className="home-skel__track">
                {SKELETON_POSTERS.map((_, i) => (
                  <div key={i} className="skeleton home-skel__poster" />
                ))}
              </div>
            </div>
          ))}
        </div>
      </div>
    )
  }
  if (status === 'error') {
    return (
      <div className="home">
        <TopNav
          current="home"
          solid
          onGoHome={() => {}}
          onOpenLibrary={onOpenLibrary}
          onOpenSettings={onOpenSettings}
        />
        <HomeErrorState onRetry={() => setRetryKey((k) => k + 1)} />
      </div>
    )
  }

  return (
    <div className={`home${visible ? ' screen-enter' : ''}`}>
      <TopNav
        current="home"
        onGoHome={() => {}}
        onOpenLibrary={onOpenLibrary}
        onOpenSettings={onOpenSettings}
      />
      <div className="home__hero-wrap">
        <Hero media={featured[heroIndex] ?? null} />
      </div>
      <div className="home__rails">
        {rails.map((rail) => (
          <Rail
            key={rail.title}
            rail={rail}
            onSelect={onSelect}
          />
        ))}
      </div>
    </div>
  )
}

function HomeErrorState({ onRetry }: { onRetry: () => void }) {
  const { ref, focused, focusSelf } = useFocusable<HTMLButtonElement>({
    onSelect: onRetry,
    scrollMode: 'top',
  })
  const focusSelfRef = useRef(focusSelf)
  focusSelfRef.current = focusSelf

  useEffect(() => {
    focusSelfRef.current()
  }, [])

  return (
    <div className="screen-msg screen-msg--error">
      <span>Failed to load. Check network connection.</span>
      <button
        ref={ref}
        type="button"
        className={`topnav__pill retry-pill${focused ? ' topnav__pill--focused' : ''}`}
        onClick={onRetry}
      >
        Retry
      </button>
    </div>
  )
}
