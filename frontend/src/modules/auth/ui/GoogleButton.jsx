import { buttonClass } from '../../../shared/ui'
import { SessionRetry } from './SessionRetry'
import { useGoogleStart } from '../hooks/useGoogleStart'

export function GoogleButton() {
  const { isSignedIn, restoring, busy, switchAccount, url, needsRestart, restart, storageBlocked } = useGoogleStart()
  if (restoring === 'failed') return <SessionRetry />
  if (restoring === 'pending') return <p role="status">Checking your session…</p>
  if (isSignedIn) {
    return (
      <button type="button" className={buttonClass('secondary')} onClick={switchAccount} disabled={busy}>
        Sign out and continue with Google
      </button>
    )
  }
  if (needsRestart) {
    return (
      <>
        <button type="button" className={buttonClass('secondary')} onClick={restart}>Restart Google sign-in</button>
        {storageBlocked && <p role="alert">Allow site storage in this tab to restart Google sign-in safely.</p>}
      </>
    )
  }
  return <a href={url} className={buttonClass('secondary')}>Continue with Google</a>
}
