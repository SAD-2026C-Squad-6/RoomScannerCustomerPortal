import { create } from 'zustand'

// Shared state (FE-L05) · Auth: the login session. Writers: the Auth module (sign in, sign out) and the HTTP
// library (restore and refresh). Readers: HTTP library (token), Socket client (token), Security config (role).
//
// The access token is kept in memory only (report §6.4, Security). The refresh token is an HttpOnly cookie (#40):
// JavaScript never sees it, the browser sends it by itself, and it lets a page reload restore the session.
//
// `generation` changes on every sign in and sign out. A request started for one session carries its generation, so
// its result is dropped if the customer signed out or another account signed in meanwhile. The customer's other
// stores also empty themselves when it changes (resetOnSessionChange).

const emptySession = { accessToken: null, role: null }

function retryWindow(seconds) {
  const from = Date.now()
  return seconds > 0 ? { from, until: from + seconds * 1000 } : undefined
}

const idleSignOut = { signOut: null, signOutTarget: null, signOutWait: undefined }

export const useAuthStore = create((set, get) => ({
  ...emptySession,
  generation: 0,
  // Restoring the session after a page load: 'pending' | 'failed' (the service is down, can try again) | 'done'
  restoring: 'done',
  // A completed check can still have an unknown rotation outcome. Do not spend a pending Google ticket then.
  restoreUnknown: false,
  googleRestart: false,
  setGoogleRestart: (googleRestart) => set({ googleRestart }),
  // Signing out: null | 'working' | 'retry' (not finished, can try again) | 'signInAgain' (the outcome is unknown)
  ...idleSignOut,
  restoreWait: undefined,

  setRestoring: (restoring, seconds) => set({ restoring, restoreWait: retryWindow(seconds), restoreUnknown: false }),
  finishUnknownRestore: () => set({ restoring: 'done', restoreWait: undefined, restoreUnknown: true }),
  setSignOut: (signOut, signOutTarget = null, seconds) =>
    set({ signOut, signOutTarget, signOutWait: retryWindow(seconds) }),

  // Sign in (or switch account): a new session.
  setSession: ({ accessToken, role }) =>
    set((state) => ({ accessToken, role, ...idleSignOut, restoreUnknown: false, googleRestart: false, generation: state.generation + 1 })),

  // Sign out: no session.
  clearSession: () => set((state) => ({ ...emptySession, ...idleSignOut, generation: state.generation + 1 })),

  // A new access token for the same session (refresh, or restore after a reload). The generation stays, so the
  // booking draft survives the trip to Stripe. Returns false when the session has changed: the result is dropped.
  applyRefresh: (generation, { accessToken, role }) => {
    if (get().generation !== generation) return false
    set((state) => ({ accessToken, role: role ?? state.role }))
    return true
  },

  // The session can no longer be used: end it, but never a newer one.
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
