import { useEffect } from 'react'
import { Icon } from '@iconify/react'
import { useFocusable } from '../focus/FocusEngine'

export type NavTarget = 'home' | 'library' | 'settings'

type NavButtonProps = {
  label: string
  icon: string
  iconOnly?: boolean
  active?: boolean
  autoFocus?: boolean
  onSelect: () => void
}

function NavButton({
  label,
  icon,
  iconOnly = false,
  active,
  autoFocus,
  onSelect,
}: NavButtonProps) {
  const { ref, focused, focusSelf } = useFocusable<HTMLButtonElement>({
    isHeader: true,
    isCurrent: active,
    onSelect,
  })

  useEffect(() => {
    if (autoFocus) focusSelf()
  }, [autoFocus])

  return (
    <button
      ref={ref}
      type="button"
      aria-label={label}
      onClick={onSelect}
      className={`topnav__pill${iconOnly ? ' topnav__pill--icon-only' : ''}${
        active ? ' topnav__pill--active' : ''
      }${focused ? ' topnav__pill--focused' : ''}`}
    >
      <span className="topnav__pill-icon">
        <Icon icon={icon} width={18} height={18} />
      </span>
      {!iconOnly && <span>{label}</span>}
    </button>
  )
}

export function TopNav({
  current,
  onGoHome,
  onOpenLibrary,
  onOpenSettings,
  solid = false,
  autoFocusActive = false,
}: {
  current: NavTarget
  onGoHome: () => void
  onOpenLibrary: () => void
  onOpenSettings?: () => void
  solid?: boolean
  autoFocusActive?: boolean
}) {
  return (
    <header className={`topnav${solid ? ' topnav--solid' : ''}`}>
      <span className="topnav__brand" onClick={onGoHome}>
        Lumen
      </span>

      <nav className="topnav__pills" aria-label="Primary navigation">
        <NavButton
          label="Home"
          icon="solar:home-2-bold"
          active={current === 'home'}
          autoFocus={autoFocusActive && current === 'home'}
          onSelect={onGoHome}
        />
        <NavButton
          label="Library"
          icon="solar:video-library-bold"
          active={current === 'library'}
          autoFocus={autoFocusActive && current === 'library'}
          onSelect={onOpenLibrary}
        />
        <NavButton
          label="Settings"
          icon="solar:settings-minimalistic-bold"
          iconOnly
          active={current === 'settings'}
          autoFocus={autoFocusActive && current === 'settings'}
          onSelect={() => onOpenSettings?.()}
        />
      </nav>
    </header>
  )
}
