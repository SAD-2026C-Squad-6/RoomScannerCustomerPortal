import {
  inSessionQueue, loadCsrf, refreshNow, refreshOutcome, refusalToRetry, StaleSessionError,
} from '../../../shared/http/session'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from './authService'

// Sign out (#40 §7, #44 §2.3). Clearing the page alone does not sign anyone out: the refresh cookie would bring the
// session back on a reload. So the customer is shown as signed out only when the backend confirmed it.
// Returns true when signed out. Otherwise authStore.signOut says what the page shows (SignOutStatus).

export async function signOut() {
  const { generation, signOut: before, setSignOut } = useAuthStore.getState()
  const retryOf = refusalToRetry() // read at the click, before waiting in the queue
  setSignOut('working') // the layout hides the customer's data from here on
  const outcome = await inSessionQueue(async () => {
    if (before === 'retry') await loadCsrf().catch(() => {}) // the failed try may have used up the CSRF cookie
    return tryLogout(generation, retryOf)
  })
  if (useAuthStore.getState().generation !== generation) return false // another session started meanwhile
  if (outcome !== 'done') {
    setSignOut(outcome)
    return false
  }
  useAuthStore.getState().clearSession()
  loadCsrf().catch(() => {})
  return true
}

async function tryLogout(generation, retryOf) {
  try {
    await authService.logout()
    return 'done'
  } catch (error) {
    if (error.code !== 'ACCESS_TOKEN_EXPIRED') return afterFailedLogout(error)
  }

  // Only an expired access token may refresh, once, and then log out once more with the new token.
  // Not when the service was just busy: the customer can try again when the wait is over (retryOf).
  try {
    await refreshNow(generation, retryOf)
  } catch (error) {
    if (error instanceof StaleSessionError) return 'signInAgain'
    const outcome = refreshOutcome(error)
    if (outcome === 'ended') return 'done' // the session is already unusable
    return outcome === 'retry' ? 'retry' : 'signInAgain'
  }
  try {
    await authService.logout()
    return 'done'
  } catch (error) {
    return afterFailedLogout(error)
  }
}

// 5xx or no answer: the same request may be sent again. Anything else will not get better by repeating it.
const afterFailedLogout = (error) => (error.status === 0 || error.status >= 500 ? 'retry' : 'signInAgain')
