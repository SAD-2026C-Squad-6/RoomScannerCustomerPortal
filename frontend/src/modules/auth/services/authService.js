import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'
import { inSessionQueue, loadCsrf } from '../../../shared/http/session'

// Service layer (FE-L04): the Auth module's backend calls. No React, no state.

// Signing in changes the session cookies: wait for its turn, then get a fresh CSRF cookie for the next write.
// If that last step fails, the sign-in still worked: httpClient gets the CSRF cookie again when it is needed.
const signInCall = (path, body) =>
  inSessionQueue(async () => {
    const session = await httpClient.post(path, body)
    await loadCsrf().catch(() => {})
    return session
  })

export const authService = {
  // POST /auth/register → { customerId, status: 'PENDING_ACTIVATION' }
  register: (form) => httpClient.post(API_PATHS.auth.register, form),

  // GET /auth/activate?token=… → { customerId, status: 'ACTIVE' } · works once
  activate: (token) => httpClient.get(API_PATHS.auth.activate, { params: { token } }),

  // POST /auth/activation/resend → 202, always: the answer never says whether the email has an account
  resendActivation: (email) => httpClient.post(API_PATHS.auth.activationResend, { email }),

  // POST /auth/login → { accessToken, tokenType, expiresIn, role } + the refresh cookie
  login: ({ identifier, callingCode = null, password }) =>
    signInCall(API_PATHS.auth.login, { identifier, callingCode, password }),

  // POST /auth/logout → 204. signOut() calls it inside the session queue.
  logout: () => httpClient.post(API_PATHS.auth.logout),

  // exchangeSso queues these one-use calls and handles CSRF and session changes.
  ssoSession: (ticket) => httpClient.post(API_PATHS.auth.ssoSession, { ticket }),
  ssoRegister: (form) => httpClient.post(API_PATHS.auth.ssoRegister, form),

  // A page change, not an API call: the backend sends the browser on to Google.
  startGoogle: () => window.location.assign(authService.googleUrl),
  googleUrl: `${API_BASE_URL}${API_PATHS.auth.ssoGoogle}`,
}
