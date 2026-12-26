import { buttonClass } from '../../../shared/ui'
import { SessionRetry } from './SessionRetry'
import { useGoogleStart } from '../hooks/useGoogleStart'

export function GoogleButton() {
  const { isSignedIn, restoring, busy, switchAccount, url } = useGoogleStart()
  if (restoring === 'failed') return <SessionRetry />
  if (restoring === 'pending') return <p role="status">Checking your session…</p>
  if (isSignedIn) {
    return (
      <button type="button" className={buttonClass('secondary')} onClick={switchAccount} disabled={busy}>
        Sign out and continue with Google
      </button>
    )
  }
  return <a href={url} className={buttonClass('secondary')}>Continue with Google</a>
}
