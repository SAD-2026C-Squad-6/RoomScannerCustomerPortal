import { create } from 'zustand'

// Shared state (FE-L05) · Auth: the login session. Writer: Auth module only.
// Readers: HTTP library (token), Socket client (token), Security config (role).
//
// The access token is kept in memory only (report §6.4, Security).
// Where the refresh token is kept across a page reload is still an open team decision,
// so for now it is in memory too: a reload means signing in again.

const emptySession = { accessToken: null, refreshToken: null, role: null }

export const useAuthStore = create((set) => ({
  ...emptySession,
  setSession: ({ accessToken, refreshToken, role }) => set({ accessToken, refreshToken, role }),
  clearSession: () => set(emptySession),
}))

export const selectIsSignedIn = (state) => Boolean(state.accessToken)
export const selectRole = (state) => state.role

// Read-only view of the session for any reader (layout, guards, pages, modules).
// It lives here, not in the Auth module, so nobody has to import a module to read it (FE-M02).
export function useSession() {
  const isSignedIn = useAuthStore(selectIsSignedIn)
  const role = useAuthStore(selectRole)
  return { isSignedIn, role }
}
