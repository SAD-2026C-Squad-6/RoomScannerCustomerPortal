import axios from 'axios'
import { API_BASE_URL, API_PATHS } from '../config/apiPaths'
import { useAuthStore } from '../state/authStore'
import { ApiError, toApiError } from './ApiError'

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

// The last refresh that was refused because the service was busy ('retry'). Until the customer tries again by
// hand, nothing asks the busy service again: every caller gets the same error (contract §2).
// It only counts for this session and this token: a new token or another session is never held back.
let refused = null // { id, generation, accessToken, error, waitUntil }
let refusals = 0 // gives each refusal its own id

const isRefused = (generation) =>
  refused?.generation === generation && refused.accessToken === useAuthStore.getState().accessToken

function rememberRefusal(generation, error) {
  const waitUntil = Date.now() + (error.retryAfterSeconds ?? 0) * 1000
  refusals += 1
  refused = { id: refusals, generation, accessToken: useAuthStore.getState().accessToken, error, waitUntil }
}

// The same error, with the time that is left now.
function refusedError() {
  const { status, code, message, retryAfterSeconds } = refused.error
  const secondsLeft = Math.max(0, Math.ceil((refused.waitUntil - Date.now()) / 1000))
  return new ApiError({ status, code, message, retryAfterSeconds: retryAfterSeconds === null ? null : secondsLeft })
}

// For something the customer does by hand: the id of the refusal they may try again after, or null while Retry-After
// still runs. Give it to the refresh as retryOf. If the service is busy again meanwhile, that is a new refusal, and this
// id no longer fits.
export const refusalToRetry = () => (refused && Date.now() >= refused.waitUntil ? refused.id : null)

// For a button that reads something again ("Try again", "Check again", "Load more"): onClick={byHand(reload)}.
// Only these buttons say that the customer tries again. Any other click, such as opening a page, doesn't count.
let isTryingByHand = false
export const byHand = (action) => (...args) => {
  isTryingByHand = true
  // Not right after action(): most hooks send their request in an effect, a moment after the click.
  setTimeout(() => { isTryingByHand = false }, 0)
  return action(...args)
}

// The same id for a request that is being sent now, or null when it goes out by itself. A request that changes something
// (Save, Cancel booking) is sent by a button, so it counts. If a page sends one by itself, it must say so with the
// request option isAutomatic: true (a Premium payment that resumes).
export const refusalToRetryNow = ({ method, isAutomatic = false }) => {
  const isByHand = method === 'get' ? isTryingByHand : !isAutomatic
  return isByHand ? refusalToRetry() : null
}

// One refresh from the cookie. Call it only inside the session queue.
// The check for a busy service is here, where the refresh is sent, so a call that waited in the queue can't skip it.
export async function refreshNow(generation, retryOf = null) {
  if (useAuthStore.getState().generation !== generation) throw new StaleSessionError()
  if (isRefused(generation) && refused.id !== retryOf) throw refusedError()
  try {
    return await sendRefresh(generation)
  } catch (error) {
    if (refreshOutcome(error) === 'retry') rememberRefusal(generation, error)
    throw error
  }
}

async function sendRefresh(generation) {
  const { applyRefresh } = useAuthStore.getState()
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
// retryOf: only for a request that the customer sent by hand (refusalToRetryNow).
let inFlight = null // { generation, promise }
export function refreshOnce(generation, retryOf) {
  if (inFlight?.generation !== generation) {
    const flight = { generation }
    flight.promise = inSessionQueue(() => refreshNow(generation, retryOf))
      .catch((error) => {
        if (error instanceof StaleSessionError) throw error
        // Busy: the session is kept. Anything else: the customer has to sign in again.
        if (refreshOutcome(error) !== 'retry') useAuthStore.getState().clearSessionIf(generation)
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
  const retryOf = refusalToRetry() // "Try again" on the page
  setRestoring('pending')
  return inSessionQueue(async () => {
    try {
      await loadCsrf()
    } catch (error) {
      setRestoring('failed', toApiError(error).retryAfterSeconds) // nothing was changed yet, so the customer can try again
      return
    }
    try {
      await refreshNow(generation, retryOf)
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
