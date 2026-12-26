import { inSessionQueue, loadCsrf, StaleSessionError } from '../../../shared/http/session'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from './authService'

// One Google flow per tab (#41). The queue orders cookie writes but would still spend a ticket twice.
// Keep the pending call outside React so a remount or double submit shares the same request and session.
let pending = null

// A failed bootstrap is distinct from losing the response to a one-use POST.
export class SsoBootstrapError extends Error {}

function requireSignedOut(generation) {
  const current = useAuthStore.getState()
  if (current.generation !== generation || current.accessToken || current.signOut || current.restoring !== 'done') {
    throw new StaleSessionError()
  }
}

export function exchangeSso(ticket, form) {
  const purpose = form ? 'REGISTER' : 'LOGIN'
  const { generation } = useAuthStore.getState()
  if (pending) {
    if (pending.ticket === ticket && pending.purpose === purpose && pending.generation === generation) {
      return pending.promise
    }
    return Promise.reject(new StaleSessionError())
  }

  const promise = inSessionQueue(async () => {
    requireSignedOut(generation)
    try {
      await loadCsrf()
    } catch {
      throw new SsoBootstrapError()
    }
    requireSignedOut(generation)
    const session = form ? await authService.ssoRegister({ ...form, ticket }) : await authService.ssoSession(ticket)
    await loadCsrf().catch(() => {}) // The sign-in already succeeded. The next write can fetch CSRF again.
    requireSignedOut(generation)
    useAuthStore.getState().setSession(session)
  }).finally(() => {
    pending = null // Any retry needs a new user action.
  })
  pending = { ticket, purpose, generation, promise }
  return promise
}
