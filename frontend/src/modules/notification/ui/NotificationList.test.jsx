import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { EVENTS, isMockPremium, resetEventMocks, setMockPremium } from '../../../mocks/handlers/events'
import { resetNotificationMocks } from '../../../mocks/handlers/notifications'
import { server } from '../../../mocks/server'
import { formatEventStart } from '../../../shared/format/formatDate'
import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { NotificationBell } from './NotificationBell'
import { NotificationList } from './NotificationList'

// Goes through every layer: NotificationList (UI) → hooks → notificationService → httpClient → the notification mocks.
// The mocks start with a booking and an event notice (unread) and a membership notice (read).

const [JAZZ] = EVENTS
const BOOKING = 'Booking cancelled'
const EVENT = `${JAZZ.name} is coming up`
const MEMBERSHIP = 'Premium expired'

// The membership check, which the page gets from the Membership module.
async function checkMembership() {
  useMembershipStore.getState().setMembership({ isPremium: isMockPremium() })
  return true
}

function renderInbox(link = '/notifications') {
  const page = (
    <>
      <NotificationBell />
      <NotificationList onSync={checkMembership} />
    </>
  )
  const router = createMemoryRouter([{ path: '/notifications', element: page }], { initialEntries: [link] })
  render(<RouterProvider router={router} />)
  return router
}
const cardOf = async (title) => (await screen.findByRole('heading', { name: title })).closest('article')
const titles = () => screen.queryAllByRole('article').map((card) => within(card).getAllByRole('heading')[0].textContent)
const press = async (name) => fireEvent.click(await screen.findByRole('button', { name }))
const bell = (count) => screen.findByRole('link', { name: `Notifications, ${count} unread` })

const notice = (fields) => ({
  notificationId: 'n1',
  kind: 'BOOKING',
  title: 'A notice',
  body: 'Text',
  createdAt: new Date().toISOString(),
  readAt: null,
  ...fields,
})
const eventNotice = (fields) => notice({ kind: 'EVENT', event: { ...JAZZ }, suggestions: [], searchLink: '/search', ...fields })
const answer = (items, nextCursor = null) =>
  server.use(http.get('*/api/notifications', () => HttpResponse.json({ items, nextCursor, total: items.length })))

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks() // a Premium customer
  resetNotificationMocks()
  useAuthStore.getState().setSession({ accessToken: 'mock-access-token', role: 'CUSTOMER' })
})
afterEach(() => {
  cleanup()
  act(() => useAuthStore.getState().clearSession())
})

// The customer is on another page, the token has expired and the service for a new one is busy (Minh, PR #171).
describe.each([
  [503, 'AUTH_DEPENDENCY_UNAVAILABLE', {}],
  [429, 'AUTH_RATE_LIMITED', { 'Retry-After': '1' }],
])('opened with the bell while the service for a new token is busy (%i)', (status, code, headers) => {
  let refreshCalls
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] }) // only the clock: answers still come in real time
    refreshCalls = 0
    server.use(
      http.get('*/api/notifications', () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })),
      http.post('*/api/auth/refresh', () => {
        refreshCalls += 1
        return HttpResponse.json({ code, message: 'Busy' }, { status, headers })
      }),
    )
  })
  afterEach(() => vi.useRealTimers())

  it('does not ask for a new token again; only "Try again" does', async () => {
    const router = createMemoryRouter([
      { path: '/', element: <NotificationBell /> },
      { path: '/notifications', element: <NotificationList onSync={checkMembership} /> },
    ])
    render(<RouterProvider router={router} />)
    await waitFor(() => expect(refreshCalls).toBe(1)) // the number on the bell
    await new Promise((resolve) => setTimeout(resolve, 50)) // its answer is in
    vi.setSystemTime(Date.now() + 2_000) // Retry-After is over

    fireEvent.click(await bell(0))
    await screen.findByRole('button', { name: 'Try again' })
    expect(refreshCalls).toBe(1)

    await press('Try again')
    await waitFor(() => expect(refreshCalls).toBe(2))
  })
})

describe('the notices', () => {
  it('shows a booking notice with its kind, time, text and link', async () => {
    renderInbox()
    const card = within(await cardOf(BOOKING))
    expect(card.getByText(/Booking · 10 mins ago/)).toBeTruthy()
    expect(card.getByText('Unread')).toBeTruthy()
    expect(card.getByText(/Ben Thanh Guesthouse was cancelled/)).toBeTruthy()
    expect(card.getByRole('link', { name: 'View my bookings' }).getAttribute('href')).toBe('/bookings')
  })

  it('shows a membership notice that was read before', async () => {
    renderInbox()
    const card = within(await cardOf(MEMBERSHIP))
    expect(card.getByText(/Membership · 3 days ago/)).toBeTruthy()
    expect(card.getByText('Read')).toBeTruthy()
    expect(card.queryByText('Unread')).toBeNull()
    expect(card.queryByRole('button')).toBeNull()
    expect(card.getByRole('link', { name: 'View Premium' }).getAttribute('href')).toBe('/premium')
  })

  it('shows an event notice with its day in the city, two hotels and the search link', async () => {
    renderInbox()
    const card = within(await cardOf(EVENT))
    expect(await card.findByText(`${formatEventStart(JAZZ.startsAt, JAZZ.timeZone)} · ${JAZZ.location}`)).toBeTruthy()
    expect(card.getAllByRole('listitem').map((hotel) => hotel.textContent)).toEqual([
      'Harborview HostelMotel/Hostel · $78 / night4.6 / 5',
      'Bondi Coast SuitesResort · $160 / nightNo ratings yet',
    ])
    expect(card.getByRole('link', { name: 'Search stays in Sydney' }).getAttribute('href')).toBe('/search?cityId=AU-SYD')
  })

  it('shows an event with no hotels, and never follows the link it received', async () => {
    answer([eventNotice({ searchLink: 'https://evil.example/' })])
    renderInbox()
    const card = within(await cardOf('A notice'))
    expect(card.queryByRole('list')).toBeNull()
    expect((await card.findByRole('link', { name: 'Search stays in Sydney' })).getAttribute('href')).toBe('/search?cityId=AU-SYD')
    expect(card.getAllByRole('link')).toHaveLength(1)
  })

  it('shows the time in UTC when the city is not known', async () => {
    server.use(http.get('*/api/cities', () => HttpResponse.error()))
    renderInbox()
    const card = within(await cardOf(EVENT))
    expect(await card.findByText(/8:00\sPM UTC · Circular Quay/)).toBeTruthy()
    expect(card.getByRole('link', { name: 'Search stays in this city' })).toBeTruthy()
  })

  it('shows no picture for a hotel without a logo, or when the logo cannot load', async () => {
    const hotel = { name: 'Hotel', type: 'HOTEL', overallRating: 4, pricePerNight: { amount: 5000, currency: 'USD' } }
    answer([
      eventNotice({
        suggestions: [
          { ...hotel, providerId: 'p1', logoUrl: null },
          { ...hotel, providerId: 'p2', logoUrl: 'https://img.example/broken.png' },
        ],
      }),
    ])
    renderInbox()
    const card = await cardOf('A notice')
    expect(card.querySelectorAll('img')).toHaveLength(1)
    fireEvent.error(card.querySelector('img'))
    expect(card.querySelectorAll('img')).toHaveLength(0)
  })

  it('shows HTML as text, and a kind it does not know without a link', async () => {
    answer([notice({ kind: 'SOMETHING_NEW', body: '<b>bold</b>' })])
    renderInbox()
    const card = await cardOf('A notice')
    expect(within(card).getByText('<b>bold</b>')).toBeTruthy()
    expect(within(card).getByText(/Just now/)).toBeTruthy()
    expect(within(card).queryByRole('link')).toBeNull()
  })
})

describe('the list', () => {
  it('keeps Unread in the link', async () => {
    const router = renderInbox()
    await cardOf(MEMBERSHIP)
    await press('Unread')
    expect(router.state.location.search).toBe('?view=unread')
    await waitFor(() => expect(titles()).toEqual([BOOKING, EVENT]))
    await press('All')
    expect(router.state.location.search).toBe('')
    await waitFor(() => expect(titles()).toEqual([BOOKING, EVENT, MEMBERSHIP]))
  })

  it('opens Unread from the link', async () => {
    renderInbox('/notifications?view=unread')
    await cardOf(BOOKING)
    expect(titles()).toEqual([BOOKING, EVENT])
    expect(screen.getByRole('button', { name: 'Unread' }).getAttribute('aria-pressed')).toBe('true')
  })

  it('says so when there is nothing to show', async () => {
    answer([])
    renderInbox()
    expect(await screen.findByText('You have no notifications yet.')).toBeTruthy()
    await press('Unread')
    expect(await screen.findByText('No unread notifications.')).toBeTruthy()
  })

  it('shows an error, and loads again with Try again', async () => {
    server.use(http.get('*/api/notifications', () => HttpResponse.error()))
    renderInbox()
    expect(await screen.findByText(/Cannot reach the server/)).toBeTruthy()
    server.resetHandlers()
    await press('Try again')
    await cardOf(BOOKING)
  })

  it('adds the next page', async () => {
    const older = notice({ notificationId: 'n2', title: 'Second', createdAt: '2026-12-01T08:00:00Z' })
    server.use(
      http.get('*/api/notifications', ({ request }) =>
        new URL(request.url).searchParams.has('cursor')
          ? HttpResponse.json({ items: [older], nextCursor: null, total: 2 })
          : HttpResponse.json({ items: [notice({ title: 'First' })], nextCursor: 'page-2', total: 2 }),
      ),
    )
    renderInbox()
    await press('Load more')
    await cardOf('Second')
    expect(titles()).toEqual(['First', 'Second'])
    expect(screen.queryByRole('button', { name: 'Load more' })).toBeNull()
  })
})

describe('Mark as read', () => {
  it('marks only the chosen notice, and lowers the number on the bell', async () => {
    renderInbox()
    await bell(2)
    await press(`Mark as read: ${BOOKING}`)
    await bell(1)
    expect(within(await cardOf(BOOKING)).getByText('Read')).toBeTruthy()
    expect(within(await cardOf(EVENT)).getByText('Unread')).toBeTruthy()
  })

  it('takes the notice out of Unread, until there is none left', async () => {
    renderInbox('/notifications?view=unread')
    await bell(2)
    await press(`Mark as read: ${BOOKING}`)
    await waitFor(() => expect(titles()).toEqual([EVENT]))
    await press(`Mark as read: ${EVENT}`)
    expect(await screen.findByText('No unread notifications.')).toBeTruthy()
    await bell(0)
  })

  it('says so when the notice is gone, and loads the list again', async () => {
    renderInbox()
    await cardOf(EVENT)
    setMockPremium(false) // Premium ended: the backend no longer gives event notices
    await press(`Mark as read: ${EVENT}`)
    expect(await screen.findByText('This notification is no longer available.')).toBeTruthy()
    await waitFor(() => expect(titles()).toEqual([BOOKING, MEMBERSHIP]))
    await press('Unread')
    expect(screen.queryByText('This notification is no longer available.')).toBeNull()
  })

  it('shows a failure on its own card, and the notice stays unread', async () => {
    server.use(http.post('*/api/notifications/:id/read', () => HttpResponse.error()))
    renderInbox()
    await press(`Mark as read: ${BOOKING}`)
    const card = within(await cardOf(BOOKING))
    expect((await card.findByRole('alert')).textContent).toContain('Cannot reach the server')
    expect(card.getByText('Unread')).toBeTruthy()
    expect(screen.getAllByRole('alert')).toHaveLength(1)
  })
})
