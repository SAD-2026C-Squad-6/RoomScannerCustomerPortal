import axios from 'axios'
import { API_BASE_URL, API_PATHS } from '../config/apiPaths'
import { useAuthStore } from '../state/authStore'
import { toApiError } from './ApiError'

// HTTP library (FE-S03): the only place that talks HTTP to the backend.
// - adds 'Authorization: Bearer <token>' to every request;
// - on 401, refreshes the session once and retries the request;
// - turns every failure into one ApiError shape.
// Services must use httpClient; they never call axios or fetch themselves.

// A 401 from these is an answer about the credentials sent (wrong password, used SSO ticket,
// bad activation link, rejected refresh token), not an expired access token: never refresh for them.
const isAuthPath = (url = '') => url.startsWith('/auth/')

// A refresh answer that means 'this refresh token is no good': the session ends.
// Anything else (5xx, timeout, no network) is an outage: the session is kept.
const isRejectedRefresh = (apiError) => apiError.status === 400 || apiError.status === 401

export const axiosInstance = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
})

axiosInstance.interceptors.request.use((config) => {
  const { accessToken, generation } = useAuthStore.getState()
  if (accessToken && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${accessToken}`
    config._generation = generation // the session this request was sent for
  }
  return config
})

// The session changed while the request was waiting: the request is not replayed under another account.
class StaleSessionError extends Error {}

// Several requests can fail with 401 at the same moment; they all wait for one refresh of their session.
let refreshInFlight = null // { generation, promise }

async function refreshSession(generation, refreshToken) {
  const { applyRefresh, clearSessionIf } = useAuthStore.getState()
  let response
  try {
    response = await axios.post(`${API_BASE_URL}${API_PATHS.auth.refresh}`, { refreshToken })
  } catch (error) {
    const apiError = toApiError(error)
    // Rotated refresh tokens are single use: a rejected one ends its session (only that session).
    if (isRejectedRefresh(apiError)) clearSessionIf(generation)
    throw apiError
  }
  if (!applyRefresh(generation, response.data)) throw new StaleSessionError()
  return response.data.accessToken
}

function refreshOnce(generation) {
  if (refreshInFlight?.generation !== generation) {
    const { refreshToken } = useAuthStore.getState()
    if (!refreshToken) return Promise.reject(new StaleSessionError())
    const flight = { generation, promise: null }
    flight.promise = refreshSession(generation, refreshToken).finally(() => {
      if (refreshInFlight === flight) refreshInFlight = null // an old refresh never clears a newer one
    })
    refreshInFlight = flight
  }
  return refreshInFlight.promise
}

axiosInstance.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config
    const status = error.response?.status
    const generation = original?._generation
    const canRefresh =
      status === 401 &&
      original &&
      !original._retried &&
      !isAuthPath(original.url) &&
      generation !== undefined && // sent without a token: nothing to refresh
      generation === useAuthStore.getState().generation

    if (!canRefresh) return Promise.reject(toApiError(error))

    original._retried = true
    try {
      const accessToken = await refreshOnce(generation)
      if (useAuthStore.getState().generation !== generation) throw new StaleSessionError()
      original.headers.Authorization = `Bearer ${accessToken}`
      return axiosInstance(original)
    } catch (refreshError) {
      // A stale session keeps the original 401; a failed refresh reports its own error (e.g. 503, not 401).
      return Promise.reject(refreshError instanceof StaleSessionError ? toApiError(error) : toApiError(refreshError))
    }
  },
)

// Every method returns the response body. `options` takes axios options such as
// headers (e.g. Idempotency-Key) and params (query string).
export const httpClient = {
  get: (url, options) => axiosInstance.get(url, options).then((r) => r.data),
  post: (url, body, options) => axiosInstance.post(url, body, options).then((r) => r.data),
  put: (url, body, options) => axiosInstance.put(url, body, options).then((r) => r.data),
  patch: (url, body, options) => axiosInstance.patch(url, body, options).then((r) => r.data),
  delete: (url, options) => axiosInstance.delete(url, options).then((r) => r.data),
}
