import { useEffect, useRef, useState } from 'react'
import { useFocusable } from '../focus/FocusEngine'
import { TopNav } from '../components/TopNav'

export function Settings({
  watchProgressCleared,
  onClearWatchProgress,
  onGoHome,
  onOpenLibrary,
  onOpenSettings,
}: {
  watchProgressCleared: boolean
  onClearWatchProgress: () => void
  onGoHome: () => void
  onOpenLibrary: () => void
  onOpenSettings: () => void
}) {
  const [cacheCleared, setCacheCleared] = useState(false)
  const [updating, setUpdating] = useState(false)
  const [progress, setProgress] = useState(0)
  const [updateStatus, setUpdateStatus] = useState('Update')
  const [confirmClear, setConfirmClear] = useState(false)
  const updateTimerRef = useRef<number | null>(null)
  const confirmTimerRef = useRef<number | null>(null)

  useEffect(() => {
    return () => {
      if (updateTimerRef.current !== null) {
        window.clearInterval(updateTimerRef.current)
      }
      if (confirmTimerRef.current !== null) {
        window.clearTimeout(confirmTimerRef.current)
      }
    }
  }, [])

  const handleMockUpdate = () => {
    if (updating) return
    setUpdating(true)
    setProgress(0)
    setUpdateStatus('Updating…')
    let pct = 0
    updateTimerRef.current = window.setInterval(() => {
      pct += 25
      if (pct <= 100) {
        setProgress(pct)
        setUpdateStatus(`${pct}%`)
      } else {
        if (updateTimerRef.current !== null) {
          window.clearInterval(updateTimerRef.current)
          updateTimerRef.current = null
        }
        setProgress(0)
        setUpdateStatus('Update')
        setUpdating(false)
      }
    }, 350)
  }

  const handleClearProgress = () => {
    if (watchProgressCleared) return
    if (!confirmClear) {
      setConfirmClear(true)
      confirmTimerRef.current = window.setTimeout(() => {
        setConfirmClear(false)
        confirmTimerRef.current = null
      }, 4000)
      return
    }
    if (confirmTimerRef.current !== null) {
      window.clearTimeout(confirmTimerRef.current)
      confirmTimerRef.current = null
    }
    setConfirmClear(false)
    onClearWatchProgress()
  }

  const clearStatus = watchProgressCleared
    ? 'Cleared'
    : confirmClear
      ? 'Confirm'
      : 'Clear'

  return (
    <div className="settings">
      <TopNav
        current="settings"
        solid
        onGoHome={onGoHome}
        onOpenLibrary={onOpenLibrary}
        onOpenSettings={onOpenSettings}
      />

      <div className="settings__list">
        <SettingsRow
          title="App Update"
          description="Download and install the latest Lumen build"
          status={updateStatus}
          progress={updating ? Math.max(4, progress) : undefined}
          autoFocus
          onSelect={handleMockUpdate}
        />
        <SettingsRow
          title="Clear Watch Progress"
          description={
            confirmClear
              ? 'Press again to remove all saved playback positions'
              : 'Remove saved playback positions from your library'
          }
          status={clearStatus}
          onSelect={handleClearProgress}
        />
        <SettingsRow
          title="Clear Cache"
          description="Free up cached posters and artwork"
          status={cacheCleared ? 'Cleared' : '142 MB'}
          onSelect={() => setCacheCleared(true)}
        />
      </div>
    </div>
  )
}

function SettingsRow({
  title,
  description,
  status,
  progress,
  autoFocus = false,
  onSelect,
}: {
  title: string
  description: string
  status: string
  progress?: number
  autoFocus?: boolean
  onSelect: () => void
}) {
  const { ref, focused, focusSelf } = useFocusable<HTMLDivElement>({
    scrollMode: 'nearest',
    onSelect,
  })

  const focusSelfRef = useRef(focusSelf)
  focusSelfRef.current = focusSelf

  useEffect(() => {
    if (autoFocus) focusSelfRef.current()
  }, [autoFocus])

  return (
    <div
      ref={ref}
      className={`settings-row${focused ? ' settings-row--focused' : ''}`}
      onClick={onSelect}
    >
      <div className="settings-row__content">
        <span className="settings-row__text">
          <span className="settings-row__title">{title}</span>
          <span className="settings-row__desc">{description}</span>
        </span>
        <span className="settings-row__status">{status}</span>
      </div>
      {progress !== undefined && (
        <div className="settings-row__progress" aria-hidden>
          <div
            className="settings-row__progress-fill"
            style={{ width: `${progress}%` }}
          />
        </div>
      )}
    </div>
  )
}
