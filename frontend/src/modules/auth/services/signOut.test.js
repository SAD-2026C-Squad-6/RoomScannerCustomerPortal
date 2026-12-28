import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { MOCK_ACCOUNTS, resetAuthMocks } from '../../../mocks/handlers/auth'
import { server } from '../../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { useAuthStore } from '../../../shared/state/authStore'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { authService } from './authService'
import { signOut } from './signOut'

// The recovery table of #44 §2.3: signed out only when the backend confirmed it.

const signInAs = async (identifier) =>
  useAuthStore.getState().setSession(await authService.login({ identifier, password: MOCK_ACCOUNTS.password }))
const onRefresh = (answer) => server.use(http.post(`${API_BASE_URL}${API_PATHS.auth.refresh}`, answer))

describe('signOut', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetAuthMocks()
    useAuthStore.getState().clearSession()
  })

  it('ends the session, and the other stores empty themselves', async () => {
    await signInAs(MOCK_ACCOUNTS.active)
    useBookingDraftStore.getState().setDraft({ orderId: 'o-1' })
    await expect(signOut()).resolves.toBe(true)
    expect(useAuthStore.getState()).toMatchObject({ accessToken: null, signOut: null })
    expect(useBookingDraftStore.getState().draft).toBeNull()
  })

  it('refreshes an expired access token once, then signs out', async () => {
    await signInAs(MOCK_ACCOUNTS.expiredSession)
    await expect(signOut()).resolves.toBe(true)
  })

  it('is signed out when the refresh says that the session is already over', async () => {
    await signInAs(MOCK_ACCOUNTS.revokedSession)
    await expect(signOut()).resolves.toBe(true)
  })

  it('keeps the session and allows another try when sign-out did not finish', async () => {
    await signInAs(MOCK_ACCOUNTS.logoutDown)
    await expect(signOut()).resolves.toBe(false)
    expect(useAuthStore.getState().signOut).toBe('retry')
    expect(useAuthStore.getState().accessToken).not.toBeNull()
  })

  it('keeps the Google destination and refuses early refresh retries after a 429', async () => {
    await signInAs(MOCK_ACCOUNTS.expiredSession)
    let calls = 0
    onRefresh(() => {
      calls += 1
      return HttpResponse.json({ code: 'AUTH_RATE_LIMITED' }, { status: 429, headers: { 'Retry-After': '30' } })
    })
    await expect(signOut('google')).resolves.toBe(false)
    expect(useAuthStore.getState().signOutTarget).toBe('google')
    expect(useAuthStore.getState().signOutWait.until).toBeGreaterThan(Date.now())
    await expect(signOut('google')).resolves.toBe(false)
    expect(calls).toBe(1)
    useAuthStore.getState().clearSession()
    expect(useAuthStore.getState().signOutWait).toBeUndefined()
  })

  it.each([
    ['the service says nothing changed', () => HttpResponse.json({ code: 'AUTH_DEPENDENCY_UNAVAILABLE' }, { status: 503 }), 'retry'],
    ['a general 503', () => HttpResponse.json({ code: 'SERVICE_UNAVAILABLE' }, { status: 503 }), 'signInAgain'],
    ['no answer', () => HttpResponse.error(), 'signInAgain'],
  ])('when that refresh gets %s', async (_, answer, expected) => {
    await signInAs(MOCK_ACCOUNTS.expiredSession)
    onRefresh(answer)
    await expect(signOut()).resolves.toBe(false)
    expect(useAuthStore.getState().signOut).toBe(expected)
  })
})
