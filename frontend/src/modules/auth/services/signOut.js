import { inSessionQueue, loadCsrf, refreshNow, refreshOutcome, StaleSessionError } from '../../../shared/http/session'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from './authService'

// Sign out (#40 §7, #44 §2.3). Clearing the page alone does not sign anyone out: the refresh cookie would bring the
// session back on a reload. So the customer is shown as signed out only when the backend confirmed it.
// Returns true when signed out. Otherwise authStore.signOut says what the page shows (SignOutStatus).

export async function signOut(target = null) {
  const { generation, signOut: before, setSignOut } = useAuthStore.getState()
  const destination = target === 'google' ? 'google' : null
  setSignOut('working', destination) // the layout hides the customer's data from here on
  const outcome = await inSessionQueue(async () => {
    if (before === 'retry') await loadCsrf().catch(() => {}) // the failed try may have used up the CSRF cookie
    const result = await tryLogout(generation)
    // Finish this cookie write before the Google result page can start its own CSRF bootstrap.
    if (result === 'done') await loadCsrf().catch(() => {})
    return result
  })
  if (useAuthStore.getState().generation !== generation) return false // another session started meanwhile
  if (outcome !== 'done') {
    setSignOut(outcome, outcome === 'retry' ? destination : null)
    return false
  }
  useAuthStore.getState().clearSession()
  return true
}

async function tryLogout(generation) {
  try {
    await authService.logout()
    return 'done'
  } catch (error) {
    if (error.code !== 'ACCESS_TOKEN_EXPIRED') return afterFailedLogout(error)
  }

  // Only an expired access token may refresh, once, and then log out once more with the new token.
  try {
    await refreshNow(generation)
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
