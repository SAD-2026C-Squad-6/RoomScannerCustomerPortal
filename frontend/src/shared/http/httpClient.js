import axios from 'axios'
import { API_BASE_URL } from '../config/apiPaths'
import { useAuthStore } from '../state/authStore'
import { ApiError, toApiError } from './ApiError'
import { loadCsrf, refreshOnce, refusalToRetryNow, StaleSessionError } from './session'

// HTTP library (FE-S03): the only place that talks HTTP to the backend.
// - adds 'Authorization: Bearer <token>' to every request;
// - on 401 ACCESS_TOKEN_EXPIRED, refreshes the session once (from the cookie, see session.js) and retries the request;
//   any other 401 is not refreshed (Internal contract, "Authentication failure/replay contract");
// - turns every failure into one ApiError shape.
// Services must use httpClient; they never call axios or fetch themselves.

// A 401 from these is an answer about the credentials sent (wrong password, used SSO ticket,
// bad activation link), not an expired access token: never refresh for them. Sign-out has its own recovery (signOut.js).
const isAuthPath = (url = '') => url.startsWith('/auth/')

export const axiosInstance = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
})

axiosInstance.interceptors.request.use((config) => {
  const { accessToken, generation } = useAuthStore.getState()
  if (accessToken && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${accessToken}`
    config._generation = generation // the session this request was sent for
    config._retryOf = refusalToRetryNow(config) // sent by hand: may ask a busy service for a new token once more
  }
  return config
})

// Nothing is refreshed or sent again for a session that has changed or is being signed out.
const isCurrent = (generation) => {
  const state = useAuthStore.getState()
  return state.generation === generation && state.signOut === null
}

axiosInstance.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config
    const apiError = toApiError(error)

    // The CSRF cookie was missing or old. The backend refused before doing anything, so one more try is safe.
    // One-use SSO exchanges bootstrap explicitly and are never replayed by this interceptor.
    if (apiError.code === 'CSRF_INVALID' && original && !original._csrfRetried && !original.url?.startsWith('/auth/sso/')) {
      original._csrfRetried = true
      try {
        await loadCsrf()
      } catch {
        return Promise.reject(apiError)
      }
      return axiosInstance(original)
    }

    const generation = original?._generation
    const canRefresh =
      apiError.status === 401 &&
      apiError.code === 'ACCESS_TOKEN_EXPIRED' &&
      original &&
      !original._retried &&
      !isAuthPath(original.url) &&
      generation !== undefined && // sent without a token: nothing to refresh
      isCurrent(generation)

    if (!canRefresh) return Promise.reject(apiError)

    original._retried = true
    try {
      const accessToken = await refreshOnce(generation, original._retryOf)
      if (!isCurrent(generation)) throw new StaleSessionError()
      original.headers.Authorization = `Bearer ${accessToken}`
      return axiosInstance(original)
    } catch (refreshError) {
      // A stale session keeps the original 401; a failed refresh reports its own error (e.g. 503, not 401).
      // Either way the request itself was refused with its 401, so it changed nothing.
      if (refreshError instanceof StaleSessionError) return Promise.reject(apiError)
      const failure = toApiError(refreshError)
      return Promise.reject(new ApiError({ ...failure, message: failure.message, notApplied: true }))
    }
  },
)

// Every method returns the response body. `options` takes axios options such as
// headers (e.g. Idempotency-Key) and params (query string), and isAutomatic (see refusalToRetryNow in session.js).
export const httpClient = {
  get: (url, options) => axiosInstance.get(url, options).then((r) => r.data),
  post: (url, body, options) => axiosInstance.post(url, body, options).then((r) => r.data),
  put: (url, body, options) => axiosInstance.put(url, body, options).then((r) => r.data),
  patch: (url, body, options) => axiosInstance.patch(url, body, options).then((r) => r.data),
  delete: (url, options) => axiosInstance.delete(url, options).then((r) => r.data),
}
