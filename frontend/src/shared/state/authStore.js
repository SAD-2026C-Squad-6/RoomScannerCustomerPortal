import { create } from 'zustand'

// Shared state (FE-L05) · Auth: the login session. Writer: Auth module (sign in, sign out) and the
// HTTP library (token refresh only). Readers: HTTP library (token), Socket client (token), Security config (role).
//
// The access token is kept in memory only (report §6.4, Security).
// Where the refresh token is kept across a page reload is still an open team decision (#40),
// so for now it is in memory too: a reload means signing in again.
//
// `generation` changes on every sign in and sign out. A token refresh started for one session
// carries its generation, so its result is dropped if the customer signed out or another account
// signed in meanwhile: an old refresh can never overwrite a newer session.

const emptySession = { accessToken: null, refreshToken: null, role: null }

export const useAuthStore = create((set, get) => ({
  ...emptySession,
  generation: 0,

  // Sign in (or switch account): a new session.
  setSession: ({ accessToken, refreshToken, role }) =>
    set((state) => ({ accessToken, refreshToken, role, generation: state.generation + 1 })),

  // Sign out: no session.
  clearSession: () => set((state) => ({ ...emptySession, generation: state.generation + 1 })),

  // Token refresh: the same session gets a new token pair, only if it is still the current session.
  // Returns false when the session has changed, so the caller drops the result.
  applyRefresh: (generation, { accessToken, refreshToken, role }) => {
    if (get().generation !== generation) return false
    set((state) => ({ accessToken, refreshToken, role: role ?? state.role }))
    return true
  },

  // A refresh token was rejected: end that session, but never a newer one.
  clearSessionIf: (generation) => {
    if (get().generation === generation) get().clearSession()
  },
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
