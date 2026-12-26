import { buttonClass } from '../../../shared/ui'
import { useGoogleStart } from '../hooks/useGoogleStart'

export function GoogleButton() {
  const { isSignedIn, restoring, busy, switchAccount, url } = useGoogleStart()
  if (restoring !== 'done') {
    return <p role="status">{restoring === 'pending' ? 'Checking your session…' : 'Check your session before using Google.'}</p>
  }
  if (isSignedIn) {
    return (
      <button type="button" className={buttonClass('secondary')} onClick={switchAccount} disabled={busy}>
        Sign out and continue with Google
      </button>
    )
  }
  return <a href={url} className={buttonClass('secondary')}>Continue with Google</a>
}
