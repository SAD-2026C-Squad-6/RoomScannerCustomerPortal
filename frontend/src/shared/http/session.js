import axios from 'axios'
import { API_BASE_URL, API_PATHS } from '../config/apiPaths'
import { useAuthStore } from '../state/authStore'
import { toApiError } from './ApiError'

// The browser session (#40, Internal contract §2): an HttpOnly refresh cookie plus a CSRF cookie.
// Axios copies the XSRF-TOKEN cookie into the X-XSRF-TOKEN header by itself.

// Sign in, sign out, Google sign in and refresh change the same cookies, so they run one after the other.
let queue = Promise.resolve()
export function inSessionQueue(task) {
  const result = queue.then(task)
  queue = result.catch(() => {}) // a failed task must not stop the next one
  return result
}

// GET /auth/csrf makes the backend set a fresh CSRF cookie. Needed at the start and after sign in and sign out.
export const loadCsrf = () => axios.get(`${API_BASE_URL}${API_PATHS.auth.csrf}`)

// What a failed refresh means:
//   'ended'    401: the refresh cookie is no good any more.
//   'retry'    503 AUTH_DEPENDENCY_UNAVAILABLE, or 429 AUTH_RATE_LIMITED (#82): the backend confirms that nothing
//              changed, the cookie was not used, so the session is kept. Never sent again by itself.
//   'unknown'  no answer or any other error: the cookie may already be replaced. Sending the old one again could end
//              the whole session, so it is never sent again; the customer signs in again.
export function refreshOutcome(error) {
  if (error.status === 401) return 'ended'
  if (error.status === 503 && error.code === 'AUTH_DEPENDENCY_UNAVAILABLE') return 'retry'
  if (error.status === 429 && error.code === 'AUTH_RATE_LIMITED') return 'retry'
  return 'unknown'
}

// The session changed while the request was waiting: the request is not sent again under another account.
export class StaleSessionError extends Error {}

// One refresh from the cookie. Call it only inside the session queue.
export async function refreshNow(generation) {
  const { applyRefresh } = useAuthStore.getState()
  if (useAuthStore.getState().generation !== generation) throw new StaleSessionError()
  // Plain axios, not httpClient: through httpClient a failed refresh could start another refresh.
  let response
  try {
    response = await axios.post(`${API_BASE_URL}${API_PATHS.auth.refresh}`)
  } catch (error) {
    const apiError = toApiError(error)
    if (apiError.code !== 'CSRF_INVALID') throw apiError
    // Refused before the refresh cookie was used (e.g. another tab signed out): get a new CSRF cookie, try once more.
    try {
      await loadCsrf()
      response = await axios.post(`${API_BASE_URL}${API_PATHS.auth.refresh}`)
    } catch (retryError) {
      throw toApiError(retryError)
    }
  }
  if (!applyRefresh(generation, response.data)) throw new StaleSessionError()
  return response.data.accessToken
}

// Several requests can fail with 401 at the same moment; they all wait for one refresh of their session.
let inFlight = null // { generation, promise }
export function refreshOnce(generation) {
  if (inFlight?.generation !== generation) {
    const flight = { generation }
    flight.promise = inSessionQueue(() => refreshNow(generation))
      .catch((error) => {
        // Both mean "sign in again". On 'retry' the session is kept.
        if (!(error instanceof StaleSessionError) && refreshOutcome(error) !== 'retry') {
          useAuthStore.getState().clearSessionIf(generation)
        }
        throw error
      })
      .finally(() => {
        if (inFlight === flight) inFlight = null // an old refresh never clears a newer one
      })
    inFlight = flight
  }
  return inFlight.promise
}

// On page load: is there still a session in the cookie? A 401 just means nobody is signed in.
export function restoreSession() {
  const { generation, setRestoring } = useAuthStore.getState()
  setRestoring('pending')
  return inSessionQueue(async () => {
    try {
      await loadCsrf()
    } catch (error) {
      setRestoring('failed', toApiError(error).retryAfterSeconds) // nothing was changed yet, so the customer can try again
      return
    }
    try {
      await refreshNow(generation)
      setRestoring('done')
    } catch (error) {
      const failure = toApiError(error)
      const outcome = refreshOutcome(failure)
      if (generation !== useAuthStore.getState().generation) setRestoring('done')
      else if (outcome === 'retry') setRestoring('failed', failure.retryAfterSeconds)
      else if (outcome === 'unknown') useAuthStore.getState().finishUnknownRestore()
      else setRestoring('done')
    }
  })
}
