import { useGoogleStart } from '../hooks/useGoogleStart'

const buttonStyle = 'rounded-md border border-slate-400 px-5 py-2.5 text-center font-semibold text-gray-900'

export function GoogleButton() {
  const { isSignedIn, restoring, busy, switchAccount, url } = useGoogleStart()
  if (restoring !== 'done') {
    return <p role="status">{restoring === 'pending' ? 'Checking your session…' : 'Check your session before using Google.'}</p>
  }
  if (isSignedIn) {
    return (
      <button type="button" className={buttonStyle} onClick={switchAccount} disabled={busy}>
        Sign out and continue with Google
      </button>
    )
  }
  return <a href={url} className={buttonStyle}>Continue with Google</a>
}
