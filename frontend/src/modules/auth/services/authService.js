import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Auth module's backend calls. No React, no state.

export const authService = {
  // POST /auth/login → { accessToken, tokenType, expiresIn, refreshToken, role } · 423 when locked
  login: ({ identifier, callingCode = null, password }) =>
    httpClient.post(API_PATHS.auth.login, { identifier, callingCode, password }),

  // POST /auth/logout → 204
  logout: () => httpClient.post(API_PATHS.auth.logout),
}
