import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { http } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { EVENTS } from '../../../mocks/handlers/events'
import { server } from '../../../mocks/server'
import { connectNotificationSocket } from '../../../shared/socket/socketClient'
import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { NotificationToasts } from './NotificationToasts'

// The test plays the server: push() sends a live notice.
vi.mock('../../../shared/socket/socketClient', () => ({ connectNotificationSocket: vi.fn() }))

const [JAZZ] = EVENTS
const notice = (fields) => ({
  notificationId: 'n1', kind: 'BOOKING', title: 'Booking confirmed', body: 'See you soon.',
  createdAt: new Date().toISOString(), readAt: null, ...fields,
})
const eventNotice = () =>
  notice({
    kind: 'EVENT', title: 'Jazz is coming up', event: { ...JAZZ },
    suggestions: [{ providerId: 'p1', name: 'Harborview Hostel', logoUrl: null, type: 'HOTEL', overallRating: 4.6, pricePerNight: { amount: 7800, currency: 'USD' } }],
  })

let onNotification
let onReady
const push = (notification) => act(() => onNotification(notification))
const onSync = vi.fn().mockResolvedValue(true)

function renderToasts() {
  const page = <NotificationToasts onSync={onSync} />
  const router = createMemoryRouter([{ path: '*', element: page }])
  render(<RouterProvider router={router} />)
  return router
}
const toasts = () => within(screen.getByRole('list', { name: 'New notifications' })).queryAllByText(/Booking confirmed|coming up/)
const toast = () => toasts()[0].closest('li')
const seconds = (count) => act(() => vi.advanceTimersByTimeAsync(count * 1000))

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  connectNotificationSocket.mockReset().mockImplementation((callbacks) => {
    onNotification = callbacks.onNotification
    onReady = callbacks.onReady
    return () => {}
  })
  useAuthStore.getState().setSession({ accessToken: 'mock-access-token', role: 'CUSTOMER' })
})
afterEach(() => {
  cleanup()
  vi.useRealTimers()
  act(() => useAuthStore.getState().clearSession())
})

describe('NotificationToasts', () => {
  it('shows kind, title, text and link, and following the link closes it', () => {
    const router = renderToasts()
    push(notice())
    expect(within(toast()).getByText('Booking')).toBeTruthy()
    expect(within(toast()).getByText('See you soon.')).toBeTruthy()
    fireEvent.click(screen.getByRole('link', { name: 'View my bookings' }))
    expect(router.state.location.pathname).toBe('/bookings')
    expect(toasts()).toHaveLength(0)
  })

  it('shows an event with its hotel, rating and search link', async () => {
    renderToasts()
    act(() => useMembershipStore.getState().setMembership({ isPremium: true })) // event notices are only for Premium
    act(() => onReady())
    push(eventNotice())
    await screen.findByText('Jazz is coming up') // it waits for the inbox and the membership
    expect(within(toast()).getByText('Harborview Hostel')).toBeTruthy()
    expect(within(toast()).getByText('4.6 / 5')).toBeTruthy()
    fireEvent.click(await screen.findByRole('link', { name: 'Search stays in Sydney' }))
    expect(toasts()).toHaveLength(0)
  })

  it('loads the cities only for an event', () => {
    let isAsked = false
    server.use(http.get('*/api/cities', () => void (isAsked = true)))
    renderToasts()
    push(notice())
    expect(isAsked).toBe(false)
  })

  it('closes with its button, and the notice stays unread', () => {
    renderToasts()
    push(notice())
    push(notice({ notificationId: 'n2', title: 'Jazz is coming up' }))
    fireEvent.click(screen.getByRole('button', { name: 'Close: Booking confirmed' }))
    expect(toasts().map((title) => title.textContent)).toEqual(['Jazz is coming up'])
    expect(useNotificationStore.getState().items.every((item) => item.readAt === null)).toBe(true)
  })

  it('closes by itself after 8 seconds, also when another one arrives meanwhile', async () => {
    vi.useFakeTimers()
    renderToasts()
    push(notice())
    await seconds(5)
    push(notice({ notificationId: 'n2', title: 'Jazz is coming up' }))
    await seconds(2.9)
    expect(toasts()).toHaveLength(2)
    await seconds(0.1)
    expect(toasts().map((title) => title.textContent)).toEqual(['Jazz is coming up'])
    await seconds(5)
    expect(toasts()).toHaveLength(0)
  })

  it('stays while the customer points at it or has the focus in it', async () => {
    vi.useFakeTimers()
    renderToasts()
    push(notice())
    const close = screen.getByRole('button', { name: /^Close/ })
    fireEvent.mouseEnter(toast())
    fireEvent.focus(close)
    fireEvent.mouseLeave(toast())
    await seconds(20)
    expect(toasts()).toHaveLength(1)
    fireEvent.blur(close)
    await seconds(8)
    expect(toasts()).toHaveLength(0)
  })
})
