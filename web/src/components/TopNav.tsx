import { Icon } from '@iconify/react'
import { useFocusable } from '../focus/FocusEngine'

export type NavTarget = 'home' | 'library' | 'settings'

type NavButtonProps = {
  label: string
  icon: string
  active?: boolean
  onSelect: () => void
}

function NavButton({ label, icon, active, onSelect }: NavButtonProps) {
  const { ref, focused } = useFocusable<HTMLButtonElement>({
    isHeader: true,
    isCurrent: active,
    onSelect,
  })

  return (
    <button
      ref={ref}
      type="button"
      className={`topnav__pill${active ? ' topnav__pill--active' : ''}${
        focused ? ' topnav__pill--focused' : ''
      }`}
    >
      <span className="topnav__pill-icon">
        <Icon icon={icon} width={18} height={18} />
      </span>
      <span>{label}</span>
    </button>
  )
}

export function TopNav({
  current,
  onGoHome,
  onOpenLibrary,
  onOpenSettings,
  solid = false,
}: {
  current: NavTarget
  onGoHome: () => void
  onOpenLibrary: () => void
  onOpenSettings?: () => void
  solid?: boolean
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
          onSelect={onGoHome}
        />
        <NavButton
          label="Library"
          icon="solar:video-library-bold"
          active={current === 'library'}
          onSelect={onOpenLibrary}
        />
        <NavButton
          label="Settings"
          icon="solar:settings-minimalistic-bold"
          active={current === 'settings'}
          onSelect={() => onOpenSettings?.()}
        />
      </nav>
    </header>
  )
}
