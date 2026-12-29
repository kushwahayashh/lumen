import { useEffect, useRef, useState } from 'react'
import { Icon } from '@iconify/react'
import { useFocusable } from '../focus/FocusEngine'
import { TopNav } from '../components/TopNav'
import {
  fetchLibrary,
  type LibraryFile,
  type LibraryItem,
  type LibraryListing,
} from '../api/library'

const SKELETON_ROWS = Array.from({ length: 8 })

type Status = 'loading' | 'ready' | 'error'

/**
 * File-manager style library, backed by the Lumen Library backend. The current
 * path lives in App so the global Back button can climb folders before closing
 * the whole screen; this component fetches and renders the level at that path
 * and reports folder-opens / file-picks up.
 */
export function Library({
  path,
  hideProgress = false,
  onGoHome,
  onOpenFolder,
  onOpenSettings,
  onPlayFile,
}: {
  path: string
  hideProgress?: boolean
  onGoHome: () => void
  onOpenFolder: (folderPath: string) => void
  onOpenSettings: () => void
  onPlayFile: (file: LibraryFile) => void
}) {
  const [listing, setListing] = useState<LibraryListing | null>(null)
  const [status, setStatus] = useState<Status>('loading')
  const [retryKey, setRetryKey] = useState(0)

  useEffect(() => {
    let alive = true
    setStatus('loading')
    fetchLibrary(path)
      .then((data) => {
        if (!alive) return
        setListing(data)
        setStatus('ready')
      })
      .catch((err) => {
        console.error(err)
        if (alive) setStatus('error')
      })
    return () => {
      alive = false
    }
  }, [path, retryKey])

  return (
    <div className="library">
      <TopNav
        current="library"
        solid
        onGoHome={onGoHome}
        onOpenLibrary={() => onOpenFolder('/')}
        onOpenSettings={onOpenSettings}
      />

      <Breadcrumb path={path} onNavigate={onOpenFolder} />


      {status === 'loading' && (
        <div className="lib-skel__list" aria-busy="true" aria-label="Loading">
          {SKELETON_ROWS.map((_, i) => (
            <div key={i} className="skeleton lib-skel__row" />
          ))}
        </div>
      )}
      {status === 'error' && (
        <LibraryErrorState onRetry={() => setRetryKey((k) => k + 1)} />
      )}
      {status === 'ready' && listing && listing.items.length === 0 && (
        <div className="library__msg">This folder is empty.</div>
      )}
      {status === 'ready' && listing && listing.items.length > 0 && (
        <div className="library__list">
          {listing.items.map((item) => (
            <Row
              key={item.path}
              item={item}
              hideProgress={hideProgress}
              onOpenFolder={onOpenFolder}
              onPlayFile={onPlayFile}
            />
          ))}
        </div>
      )}
    </div>
  )
}

/**
 * Location trail, always rooted at "Home" ("Home › Breaking Bad › S01").
 * Each crumb is focusable and navigates to that folder level when selected, so
 * clicking a crumb climbs back up the tree.
 */
function Breadcrumb({
  path,
  onNavigate,
}: {
  path: string
  onNavigate: (folderPath: string) => void
}) {
  const names = path.split('/').filter(Boolean)
  // Build the (label, target-path) pairs: Home at root, then each folder level.
  const crumbs = [
    { label: 'Home', target: '/' },
    ...names.map((name, i) => ({
      label: name,
      target: '/' + names.slice(0, i + 1).join('/'),
    })),
  ]

  // The whole bar is one focusable item, like a list row. Selecting it climbs
  // one folder up (to the parent of the current level).
  const parentTarget = crumbs.length > 1 ? crumbs[crumbs.length - 2].target : '/'
  const { ref, focused, focusSelf } = useFocusable<HTMLDivElement>({
    scrollMode: 'nearest',
    onSelect: () => onNavigate(parentTarget),
  })

  const focusSelfRef = useRef(focusSelf)
  focusSelfRef.current = focusSelf

  useEffect(() => {
    focusSelfRef.current()
  }, [path])

  return (
    <div
      ref={ref}
      className={`library__crumbbar${
        focused ? ' library__crumbbar--focused' : ''
      }`}
      onClick={() => onNavigate(parentTarget)}
    >
      <span className="library__crumb-icon" aria-hidden>
        <Icon icon="solar:multiple-forward-left-bold" width={18} height={18} />
      </span>
      <div className="library__crumbs">
        {crumbs.map((crumb, i) => {
          const isLast = i === crumbs.length - 1
          return (
            <span key={crumb.target} className="library__crumb-part">
              {i > 0 && <span className="library__crumb-sep">/</span>}
              <span
                className={`library__crumb${
                  isLast ? ' library__crumb--current' : ''
                }`}
              >
                {crumb.label}
              </span>
            </span>
          )
        })}
      </div>
    </div>
  )
}

/**
 * MOCK: fake watch-progress so we can preview the resume bar styling. Hashes the
 * file path to a stable fraction; ~40% of files get a bar, the rest none. This
 * stands in for the native WatchProgressStore the Android build reads back.
 */
function mockProgress(item: LibraryItem): number {
  if (item.type === 'folder') return 0
  let h = 0
  for (let i = 0; i < item.path.length; i++) {
    h = (h * 31 + item.path.charCodeAt(i)) >>> 0
  }
  if (h % 5 >= 2) return 0 // ~60% have no progress
  return 0.08 + ((h >>> 3) % 85) / 100 // 0.08 .. 0.93
}

function formatDuration(sec: number): string {
  const total = Math.max(0, Math.round(sec))
  const h = Math.floor(total / 3600)
  const m = Math.floor((total % 3600) / 60)
  if (h > 0) return `${h}h ${m}m`
  return `${Math.max(1, m)}m`
}

function LibraryErrorState({ onRetry }: { onRetry: () => void }) {
  const { ref, focused, focusSelf } = useFocusable<HTMLButtonElement>({
    scrollMode: 'nearest',
    onSelect: onRetry,
  })
  const focusSelfRef = useRef(focusSelf)
  focusSelfRef.current = focusSelf

  useEffect(() => {
    focusSelfRef.current()
  }, [])

  return (
    <div className="library__msg library__msg--error">
      <span>Failed to load the library.</span>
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

function Row({
  item,
  hideProgress,
  onOpenFolder,
  onPlayFile,
}: {
  item: LibraryItem
  hideProgress: boolean
  onOpenFolder: (folderPath: string) => void
  onPlayFile: (file: LibraryFile) => void
}) {
  const isFolder = item.type === 'folder'
  const progress = hideProgress ? 0 : mockProgress(item)
  const durationLabel = !isFolder
    ? item.durationFormatted ||
      (item.duration ? formatDuration(item.duration) : null)
    : null
  const { ref, focused } = useFocusable<HTMLDivElement>({
    scrollMode: 'nearest',
    onSelect: () => {
      if (isFolder) onOpenFolder(item.path)
      else onPlayFile(item)
    },
  })

  return (
    <div
      ref={ref}
      className={`lib-row${focused ? ' lib-row--focused' : ''}`}
      onClick={() => {
        if (isFolder) onOpenFolder(item.path)
        else onPlayFile(item)
      }}
    >
      <div className="lib-row__content">
        <span className="lib-row__icon" aria-hidden>
          <Icon
            icon={
              isFolder
                ? 'solar:folder-bold'
                : 'solar:camera-square-bold'
            }
            width={19}
            height={19}
          />
        </span>
        <span className="lib-row__name">{item.name}</span>
        {!isFolder && (durationLabel || item.sizeFormatted) && (
          <span className="lib-row__meta">
            <span className="lib-row__size lib-row__duration">
              {durationLabel ?? ''}
            </span>
            <span className="lib-row__size lib-row__filesize">
              {item.sizeFormatted ?? ''}
            </span>
          </span>
        )}
      </div>
      {progress > 0 && (
        <div className="lib-row__progress" aria-hidden>
          <div
            className="lib-row__progress-fill"
            style={{ width: `${Math.max(2, progress * 100)}%` }}
          />
        </div>
      )}
    </div>
  )
}
