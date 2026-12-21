import { useCallback, useRef, useState } from 'react'
import { FocusProvider, type FocusApi } from './focus/FocusEngine'
import { Home } from './screens/Home'
import { Library } from './screens/Library'
import { Details } from './screens/Details'
import { Settings } from './screens/Settings'
import type { NavTarget } from './components/TopNav'
import { VideoPlayer } from './components/VideoPlayer'
import type { Media } from './api/tmdb'
import { parentOf, type LibraryFile } from './api/library'

export default function App() {
  const [activeTab, setActiveTab] = useState<NavTarget>('home')
  const [selected, setSelected] = useState<Media | null>(null)
  const [playingFile, setPlayingFile] = useState<LibraryFile | null>(null)
  const [watchProgressCleared, setWatchProgressCleared] = useState(false)
  // Backend path of the current library level; "/" is the root.
  const [libraryPath, setLibraryPath] = useState('/')
  const libraryPathRef = useRef('/')
  // Imperative handle into the focus engine, populated by FocusProvider.
  const focusApi = useRef<FocusApi | null>(null)
  // The card focused before Details was opened, so Back can restore it.
  const detailsReturnFocus = useRef<string | null>(null)

  const handleSelect = useCallback((m: Media) => {
    detailsReturnFocus.current = focusApi.current?.getFocusId() ?? null
    setSelected(m)
  }, [])

  const handleCloseDetails = useCallback(() => {
    setSelected((s) => {
      if (!s) return s
      const saved = detailsReturnFocus.current
      if (saved) requestAnimationFrame(() => focusApi.current?.setFocus(saved))
      return null
    })
  }, [])

  const handleGoHome = useCallback(() => {
    setSelected(null)
    setPlayingFile(null)
    libraryPathRef.current = '/'
    setLibraryPath('/')
    setActiveTab('home')
  }, [])

  const handleOpenLibrary = useCallback(() => {
    setSelected(null)
    setPlayingFile(null)
    libraryPathRef.current = '/'
    setLibraryPath('/')
    setActiveTab('library')
  }, [])

  const handleOpenSettings = useCallback(() => {
    setSelected(null)
    setPlayingFile(null)
    setActiveTab('settings')
  }, [])

  const handleCloseLibrary = useCallback(() => {
    const cur = libraryPathRef.current
    if (cur !== '/') {
      const parent = parentOf(cur)
      libraryPathRef.current = parent
      setLibraryPath(parent)
    } else {
      setActiveTab('home')
    }
  }, [])

  const handleOpenFolder = useCallback((folderPath: string) => {
    libraryPathRef.current = folderPath
    setLibraryPath(folderPath)
  }, [])

  const handlePlayFile = useCallback((file: LibraryFile) => {
    setPlayingFile(file)
  }, [])

  // Back button routes to the topmost layer: Player → Details → Library/Settings → Home.
  const handleBack = useCallback(() => {
    if (playingFile) setPlayingFile(null)
    else if (selected) handleCloseDetails()
    else if (activeTab === 'library') handleCloseLibrary()
    else if (activeTab === 'settings') setActiveTab('home')
  }, [
    playingFile,
    selected,
    activeTab,
    handleCloseDetails,
    handleCloseLibrary,
  ])

  return (
    <FocusProvider onBack={handleBack} apiRef={focusApi}>
      {/* Home stays mounted so its rails data, scroll position and focused
          card all survive a round-trip into Library/Details/Settings. */}
      <div
        style={{
          display: selected || activeTab !== 'home' ? 'none' : 'contents',
        }}
      >
        <Home
          visible={!selected && activeTab === 'home' && !playingFile}
          onSelect={handleSelect}
          onOpenLibrary={handleOpenLibrary}
          onOpenSettings={handleOpenSettings}
        />
      </div>
      {activeTab === 'library' && (
        <div style={{ display: selected ? 'none' : 'contents' }}>
          <Library
            path={libraryPath}
            hideProgress={watchProgressCleared}
            onGoHome={handleGoHome}
            onOpenFolder={handleOpenFolder}
            onOpenSettings={handleOpenSettings}
            onPlayFile={handlePlayFile}
          />
        </div>
      )}
      {activeTab === 'settings' && !selected && (
        <Settings
          watchProgressCleared={watchProgressCleared}
          onClearWatchProgress={() => setWatchProgressCleared(true)}
          onGoHome={handleGoHome}
          onOpenLibrary={handleOpenLibrary}
          onOpenSettings={handleOpenSettings}
        />
      )}
      {selected && <Details media={selected} />}
      {playingFile && (
        <VideoPlayer
          file={playingFile}
          onClose={() => setPlayingFile(null)}
        />
      )}
    </FocusProvider>
  )
}
