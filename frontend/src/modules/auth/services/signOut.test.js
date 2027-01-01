import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MOCK_ACCOUNTS, resetAuthMocks } from '../../../mocks/handlers/auth'
import { server } from '../../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'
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

  // Another request found the token expired, and the service for a new one was busy (Internal contract §2).
  describe('after a refresh was refused with 429 and a wait of 60 seconds', () => {
    let refreshCalls
    let isBusy

    beforeEach(async () => {
      vi.useFakeTimers({ toFake: ['Date'] }) // only the clock: answers still come in real time
      await signInAs(MOCK_ACCOUNTS.expiredSession)
      refreshCalls = 0
      isBusy = true
      server.use(
        http.get(`${API_BASE_URL}/private`, () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED' }, { status: 401 })),
      )
      onRefresh(() => {
        refreshCalls += 1
        if (!isBusy) return undefined // the mock behind this one gives the new token
        return HttpResponse.json({ code: 'AUTH_RATE_LIMITED' }, { status: 429, headers: { 'Retry-After': '60' } })
      })
    })
    afterEach(() => vi.useRealTimers())
    const otherRequest = () => httpClient.get('/private').catch((error) => error)

    it('does not send a second refresh before the wait is over', async () => {
      await otherRequest()
      await expect(signOut()).resolves.toBe(false)
      expect(refreshCalls).toBe(1)
      expect(useAuthStore.getState().signOut).toBe('retry')
    })

    it('does not send a second refresh when it was waiting for the first one', async () => {
      const first = otherRequest()
      await vi.waitFor(() => expect(refreshCalls).toBe(1))
      await expect(signOut()).resolves.toBe(false)
      await first
      expect(refreshCalls).toBe(1)
      expect(useAuthStore.getState().signOut).toBe('retry')
    })

    it('sends one more when the wait is over, and signs out', async () => {
      await otherRequest()
      vi.setSystemTime(Date.now() + 60_000)
      isBusy = false
      await expect(signOut()).resolves.toBe(true)
      expect(refreshCalls).toBe(2)
    })
  })
})
