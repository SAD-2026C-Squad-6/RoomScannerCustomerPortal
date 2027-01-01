import {
  inSessionQueue, loadCsrf, refreshNow, refreshOutcome, refusalToRetry, StaleSessionError,
} from '../../../shared/http/session'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from './authService'

// Sign out (#40 §7, #44 §2.3). Clearing the page alone does not sign anyone out: the refresh cookie would bring the
// session back on a reload. So the customer is shown as signed out only when the backend confirmed it.
// Returns true when signed out. Otherwise authStore.signOut says what the page shows (SignOutStatus).

export async function signOut(target = null) {
  const { generation, signOut: before, signOutWait, setSignOut } = useAuthStore.getState()
  if (before === 'working' || signOutWait?.until > Date.now()) return false
  const retryOf = refusalToRetry() // read at the click, before waiting in the queue
  const destination = target === 'google' ? 'google' : null
  setSignOut('working', destination) // the layout hides the customer's data from here on
  const { outcome, retryAfterSeconds } = await inSessionQueue(async () => {
    if (before === 'retry') await loadCsrf().catch(() => {}) // the failed try may have used up the CSRF cookie
    const result = await tryLogout(generation, retryOf)
    // Finish this cookie write before the Google result page can start its own CSRF bootstrap.
    if (result.outcome === 'done') await loadCsrf().catch(() => {})
    return result
  })
  if (useAuthStore.getState().generation !== generation) return false // another session started meanwhile
  if (outcome !== 'done') {
    setSignOut(outcome, outcome === 'retry' ? destination : null, retryAfterSeconds)
    return false
  }
  useAuthStore.getState().clearSession()
  return true
}

async function tryLogout(generation, retryOf) {
  try {
    await authService.logout()
    return { outcome: 'done' }
  } catch (error) {
    if (error.code !== 'ACCESS_TOKEN_EXPIRED') return afterFailedLogout(error)
  }

  // Only an expired access token may refresh, once, and then log out once more with the new token.
  // Not when the service was just busy: the customer can try again when the wait is over (retryOf).
  try {
    await refreshNow(generation, retryOf)
  } catch (error) {
    if (error instanceof StaleSessionError) return { outcome: 'signInAgain' }
    const outcome = refreshOutcome(error)
    if (outcome === 'ended') return { outcome: 'done' } // the session is already unusable
    return outcome === 'retry'
      ? { outcome: 'retry', retryAfterSeconds: error.retryAfterSeconds }
      : { outcome: 'signInAgain' }
  }
  try {
    await authService.logout()
    return { outcome: 'done' }
  } catch (error) {
    return afterFailedLogout(error)
  }
}

// A retry is always manual. Honour the server's minimum delay even when switching to Google.
function afterFailedLogout(error) {
  if (error.status === 0 || error.status >= 500) {
    return { outcome: 'retry', retryAfterSeconds: error.retryAfterSeconds }
  }
  return { outcome: 'signInAgain' }
}
