import axios from 'axios'
import { API_BASE_URL, API_PATHS } from '../config/apiPaths'
import { useAuthStore } from '../state/authStore'
import { toApiError } from './ApiError'

// HTTP library (FE-S03): the only place that talks HTTP to the backend.
// - adds "Authorization: Bearer <token>" to every request;
// - on 401, refreshes the session once and retries the request;
// - turns every failure into one ApiError shape.
// Services must use httpClient; they never call axios or fetch themselves.

const NO_REFRESH_PATHS = [API_PATHS.auth.login, API_PATHS.auth.refresh, API_PATHS.auth.logout]

export const axiosInstance = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
})

axiosInstance.interceptors.request.use((config) => {
  const { accessToken } = useAuthStore.getState()
  if (accessToken && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${accessToken}`
  }
  return config
})

// Several requests can fail with 401 at the same moment; they all wait for one refresh.
let refreshInFlight = null

async function refreshSession() {
  const { refreshToken, setSession, clearSession } = useAuthStore.getState()
  if (!refreshToken) throw new Error('No refresh token')

  try {
    const { data } = await axios.post(`${API_BASE_URL}${API_PATHS.auth.refresh}`, { refreshToken })
    setSession({
      accessToken: data.accessToken,
      refreshToken: data.refreshToken,
      role: data.role ?? useAuthStore.getState().role,
    })
    return data.accessToken
  } catch (error) {
    // The refresh token is rotated on every refresh; a rejected one ends the session.
    clearSession()
    throw error
  }
}

axiosInstance.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config
    const status = error.response?.status
    const skipRefresh = !original || original._retried || NO_REFRESH_PATHS.includes(original.url)

    if (status === 401 && !skipRefresh) {
      original._retried = true
      try {
        refreshInFlight ??= refreshSession().finally(() => {
          refreshInFlight = null
        })
        const accessToken = await refreshInFlight
        original.headers.Authorization = `Bearer ${accessToken}`
        return axiosInstance(original)
      } catch {
        return Promise.reject(toApiError(error))
      }
    }

    return Promise.reject(toApiError(error))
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
