import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { server } from '../../../mocks/server'
import { API_BASE_URL } from '../../../shared/config/apiPaths'
import { byHand } from '../../../shared/http/session'
import { useAuthStore } from '../../../shared/state/authStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { useBookingDetails } from './useBookingDetails'

// A notice about the booking arrives while its details are open.
const push = (notificationId) =>
  act(() => useNotificationStore.getState().addPushed({
    notificationId, kind: 'BOOKING', createdAt: '2099-01-01T00:00:00Z', readAt: null, booking: { orderId: 'o-1' },
  }))
const wait = () => act(() => new Promise((resolve) => setTimeout(resolve, 50))) // time for an answer to reach the hook

describe('useBookingDetails, when a notice about the booking arrives', () => {
  beforeEach(() => useAuthStore.getState().setSession({ accessToken: 'old-token', role: 'CUSTOMER' }))
  afterEach(() => {
    cleanup()
    act(() => useAuthStore.getState().clearSession())
    vi.useRealTimers()
  })

  it('drops the slow answer from before the notice', async () => {
    const answers = []
    server.use(
      http.get(`${API_BASE_URL}/orders/:orderId`, async () => {
        const status = await new Promise((resolve) => answers.push(resolve))
        return HttpResponse.json({ orderId: 'o-1', status })
      }),
    )
    const hook = renderHook(() => useBookingDetails('o-1'))
    await waitFor(() => expect(answers).toHaveLength(1))
    push('n-1')
    await waitFor(() => expect(answers).toHaveLength(2))
    answers[1]('CONFIRMED')
    await waitFor(() => expect(hook.result.current.booking?.status).toBe('CONFIRMED'))
    answers[0]('PENDING_APPROVAL')
    await wait()
    expect(hook.result.current.booking.status).toBe('CONFIRMED')
  })

  // The service for a new token is busy: loading by itself never asks it a second time, only "Try again" does.
  it.each([
    [503, 'AUTH_DEPENDENCY_UNAVAILABLE', {}],
    [429, 'AUTH_RATE_LIMITED', { 'Retry-After': '1' }],
  ])('asks a busy sign-in service only once (%i), and "Try again" still works', async (busy, code, headers) => {
    vi.useFakeTimers({ toFake: ['Date'] }) // only the clock: answers still come in real time
    let isExpired = false
    let refreshCalls = 0
    server.use(
      http.get(`${API_BASE_URL}/orders/:orderId`, ({ request }) =>
        isExpired && request.headers.get('Authorization') === 'Bearer old-token'
          ? HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })
          : HttpResponse.json({ orderId: 'o-1', status: isExpired ? 'CONFIRMED' : 'PENDING_APPROVAL' }),
      ),
      http.post(`${API_BASE_URL}/auth/refresh`, () => {
        refreshCalls += 1
        if (refreshCalls === 1) return HttpResponse.json({ code, message: 'Busy' }, { status: busy, headers })
        return HttpResponse.json({ accessToken: 'new-token', role: 'CUSTOMER' })
      }),
    )
    const hook = renderHook(() => useBookingDetails('o-1'))
    await waitFor(() => expect(hook.result.current.status).toBe('success'))

    isExpired = true
    push('n-1')
    await waitFor(() => expect(hook.result.current.status).toBe('error'))
    vi.setSystemTime(Date.now() + 2_000) // Retry-After is over
    push('n-2')
    await wait()
    expect(hook.result.current.status).toBe('error')
    expect(refreshCalls).toBe(1)

    act(() => byHand(hook.result.current.reload)())
    await waitFor(() => expect(hook.result.current.booking.status).toBe('CONFIRMED'))
    expect(refreshCalls).toBe(2)
  })
})
