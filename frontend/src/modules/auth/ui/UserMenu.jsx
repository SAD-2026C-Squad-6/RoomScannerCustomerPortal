import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useSession } from '../../../shared/state/authStore'
import { useProfileStore } from '../../../shared/state/profileStore'
import { buttonClass } from '../../../shared/ui'
import { useLogout } from '../hooks/useLogout'

// The avatar in the header with Profile and Sign out; "Sign in" for a guest.

const ITEM = 'block w-full cursor-pointer px-4 py-2.5 text-left text-sm text-gray-900 no-underline hover:bg-gray-100'

export function UserMenu() {
  const { isSignedIn, role } = useSession()
  const { email, avatarUrl, avatarFailed, reportAvatarFailed } = useProfileStore()
  const { logout } = useLogout()
  const [isOpen, setIsOpen] = useState(false)

  if (!isSignedIn) return <Link to={ROUTES.login} className={buttonClass('primary', 'sm')}>Sign in</Link>

  const close = () => setIsOpen(false)
  return (
    <div
      className="relative"
      onKeyDown={(event) => event.key === 'Escape' && close()}
      onBlur={(event) => !event.currentTarget.contains(event.relatedTarget) && close()}
    >
      <button
        type="button"
        aria-label="Account menu"
        aria-expanded={isOpen}
        className="rs-press flex size-10 cursor-pointer items-center justify-center overflow-hidden rounded-full border border-gold/70 bg-premium font-heading text-lg font-semibold text-gold"
        onClick={() => setIsOpen(!isOpen)}
      >
        {avatarUrl && !avatarFailed ? (
          <img src={avatarUrl} alt="" className="size-full object-cover" onError={reportAvatarFailed} />
        ) : (
          (email ?? role ?? '?')[0].toUpperCase()
        )}
      </button>
      {isOpen && (
        <div className="absolute right-0 z-40 mt-2 w-48 overflow-hidden rounded-xl border border-slate-300 bg-white py-1 shadow-xl">
          {role === 'CUSTOMER' && <Link to={ROUTES.profile} className={ITEM} onClick={close}>Profile</Link>}
          <button type="button" className={ITEM} onClick={logout}>Sign out</button>
        </div>
      )}
    </div>
  )
}
