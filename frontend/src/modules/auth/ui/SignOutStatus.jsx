import { Button } from '../../../shared/ui'
import { useLogout } from '../hooks/useLogout'

// Replaces the page while signing out, and when sign-out did not finish: the customer's data stays hidden.
export function SignOutStatus() {
  const { status, logout, signInAgain, secondsLeft } = useLogout()
  if (status === 'working') return <p role="status">Signing out…</p>
  return (
    <section role="alert" className="flex flex-col items-start gap-4">
      <p className="m-0">
        {status === 'retry' ? "Sign-out didn't finish. Try again." : "We couldn't confirm your sign-out. Please sign in again."}
      </p>
      {status === 'retry' ? (
        <Button onClick={logout} disabled={secondsLeft > 0}>
          {secondsLeft > 0 ? 'Try again in ' + secondsLeft + 's' : 'Try again'}
        </Button>
      ) : <Button onClick={signInAgain}>Sign in again</Button>}
    </section>
  )
}
