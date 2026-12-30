import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { resetBookingMocks } from '../../../mocks/handlers/booking'
import { server } from '../../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { useAuthStore } from '../../../shared/state/authStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { BookingTable } from './BookingTable'

// UI → hooks → services → httpClient → the MSW mocks of GET /bookings/me, POST /orders/{id}/cancel, GET /orders/{id}.

function renderTable() {
  const router = createMemoryRouter([{ path: '/bookings', element: <BookingTable /> }, { path: '/reviews/new', element: <p>Review form</p> }], {
    initialEntries: ['/bookings'],
  })
  render(<RouterProvider router={router} />)
  return router
}

const group = (name) => screen.getByRole('region', { name })
const row = (provider) => screen.getByText(provider).closest('li')

describe('BookingTable', () => {
  afterEach(() => {
    cleanup()
    resetBookingMocks()
    useNotificationStore.setState({ items: [] })
  })

  it('shows the three groups, two bookings in each', async () => {
    renderTable()
    expect(await screen.findByRole('region', { name: 'Pending and Active' })).toBeTruthy()
    for (const name of ['Pending and Active', 'Not Reviewed', 'Past']) {
      expect(within(group(name)).getAllByRole('listitem')).toHaveLength(2)
    }
    expect(within(row('Harborview Hostel')).getByText('Waiting for receptionist approval')).toBeTruthy()
    expect(within(row('Yarra Laneway Inn')).getByText('Confirmed')).toBeTruthy()
    expect(within(row('Ben Thanh Guesthouse')).getByText('Return payout: pending')).toBeTruthy()
    expect(within(row('Fitzroy Courtyard Lodge')).getByText('Reviewed')).toBeTruthy()
  })

  it('shows an empty message for a group without bookings', async () => {
    server.use(http.get(`${API_BASE_URL}${API_PATHS.bookings.mine}`, () => HttpResponse.json({ pendingActive: [], notReviewed: [], past: [] })))
    renderTable()
    expect(await screen.findByText('No past bookings.')).toBeTruthy()
  })

  it('requests a cancellation: the row shows "Cancellation requested" and a disabled Pending button', async () => {
    renderTable()
    await screen.findByText('Harborview Hostel')
    fireEvent.click(within(row('Harborview Hostel')).getByRole('button', { name: 'Request cancellation' }))
    expect(await within(row('Harborview Hostel')).findByText('Cancellation requested')).toBeTruthy()
    expect(within(row('Harborview Hostel')).getByRole('button', { name: 'Pending' }).disabled).toBe(true)
  })

  it('shows the exact error when the stay has already started', async () => {
    renderTable()
    await screen.findByText('Yarra Laneway Inn')
    fireEvent.click(within(row('Yarra Laneway Inn')).getByRole('button', { name: 'Request cancellation' }))
    expect((await screen.findByRole('alert')).textContent).toBe('This booking can no longer be cancelled: the stay has started.')
  })

  it('still shows "Cancellation requested" after leaving the page and coming back (cancellationStatus from the API)', async () => {
    renderTable()
    await screen.findByText('Harborview Hostel')
    fireEvent.click(within(row('Harborview Hostel')).getByRole('button', { name: 'Request cancellation' }))
    await screen.findByText('Cancellation requested')
    cleanup() // leave the page and come back

    renderTable()
    await screen.findByText('Harborview Hostel')
    expect(await within(row('Harborview Hostel')).findByText('Cancellation requested')).toBeTruthy()
    expect(within(row('Harborview Hostel')).queryByRole('button', { name: 'Request cancellation' })).toBeNull()
    expect(within(row('Harborview Hostel')).getByRole('button', { name: 'Pending' }).disabled).toBe(true)
  })

  it('says the booking cannot be cancelled when the backend answers NOT_CANCELLABLE', async () => {
    server.use(
      http.post(`${API_BASE_URL}/orders/:orderId/cancel`, () =>
        HttpResponse.json({ code: 'NOT_CANCELLABLE', message: 'A cancellation is already open.', details: [] }, { status: 409 }),
      ),
    )
    renderTable()
    await screen.findByText('Harborview Hostel')
    fireEvent.click(within(row('Harborview Hostel')).getByRole('button', { name: 'Request cancellation' }))
    expect((await screen.findByRole('alert')).textContent).toBe('This booking cannot be cancelled right now.')
  })

  it('says when the hotel refused a cancellation (cancellationStatus REJECTED)', async () => {
    const pending = { orderId: 'o-1', bookingRef: 'bkg_1', providerId: 'p', providerName: 'Refused Inn', roomName: 'Double Bed',
      checkIn: '2099-01-15', checkOut: '2099-01-18', quantity: 1, total: { amount: 1000, currency: 'USD' }, status: 'CONFIRMED',
      returnPayoutStatus: null, cancellationStatus: 'REJECTED', reviewId: null }
    server.use(http.get(`${API_BASE_URL}${API_PATHS.bookings.mine}`, () => HttpResponse.json({ pendingActive: [pending], notReviewed: [], past: [] })))
    renderTable()
    await screen.findByText('Refused Inn')
    expect(within(row('Refused Inn')).getByText('The hotel refused the cancellation. The booking stays as it is.')).toBeTruthy()
    expect(within(row('Refused Inn')).getByText('Confirmed')).toBeTruthy()
  })

  it('shows the refusal when it comes while the customer is still on the page', async () => {
    const booking = { orderId: 'o-1', bookingRef: 'bkg_1', providerId: 'p', providerName: 'Refused Inn', roomName: 'Double Bed',
      checkIn: '2099-01-15', checkOut: '2099-01-18', quantity: 1, total: { amount: 1000, currency: 'USD' }, status: 'CONFIRMED',
      returnPayoutStatus: null, reviewId: null }
    let cancellationStatus = null
    server.use(
      http.get(`${API_BASE_URL}${API_PATHS.bookings.mine}`, () =>
        HttpResponse.json({ pendingActive: [{ ...booking, cancellationStatus }], notReviewed: [], past: [] }),
      ),
      http.post(`${API_BASE_URL}/orders/:orderId/cancel`, () => {
        cancellationStatus = 'REQUESTED'
        return HttpResponse.json({ orderId: 'o-1', bookingRef: 'bkg_1', cancellationStatus }, { status: 202 })
      }),
    )
    renderTable()
    await screen.findByText('Refused Inn')
    fireEvent.click(within(row('Refused Inn')).getByRole('button', { name: 'Request cancellation' }))
    await screen.findByText('Cancellation requested')

    cancellationStatus = 'REJECTED' // PP refused: the notice comes in and the list loads again
    act(() => useNotificationStore.getState().addPushed({ notificationId: 'n-1', kind: 'BOOKING', createdAt: '2099-01-01T00:00:00Z', readAt: null }))
    expect(await screen.findByText('The hotel refused the cancellation. The booking stays as it is.')).toBeTruthy()
    expect(screen.queryByText('Cancellation requested')).toBeNull()
    expect(within(row('Refused Inn')).getByText('Confirmed')).toBeTruthy()
  })

  it('loads the list again for each booking notice, also for an older one that arrives late', async () => {
    let reads = 0
    server.use(
      http.get(`${API_BASE_URL}${API_PATHS.bookings.mine}`, () => {
        reads += 1
        return HttpResponse.json({ pendingActive: [], notReviewed: [], past: [] })
      }),
    )
    const push = (notificationId, createdAt) =>
      act(() => useNotificationStore.getState().addPushed({ notificationId, kind: 'BOOKING', createdAt, readAt: null }))
    renderTable()
    await waitFor(() => expect(reads).toBe(1))
    push('newer', '2099-01-02T00:00:00Z')
    await waitFor(() => expect(reads).toBe(2))
    push('older', '2099-01-01T00:00:00Z')
    await waitFor(() => expect(reads).toBe(3))
  })

  it('opens the details modal and closes it', async () => {
    renderTable()
    await screen.findByText('Harborview Hostel')
    fireEvent.click(within(row('Harborview Hostel')).getByRole('button', { name: /^View / }))
    const dialog = await screen.findByRole('dialog', { name: 'Booking details' })
    expect(await within(dialog).findByText('Single/Twin Bed')).toBeTruthy()
    expect(within(dialog).getByText('Total paid')).toBeTruthy()
    expect(within(dialog).getByText('$234')).toBeTruthy()
    expect(within(dialog).getByText('Paid')).toBeTruthy()
    fireEvent.click(within(dialog).getByRole('button', { name: 'Close' }))
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('shows the confirmation in the open details modal, not only in the row', async () => {
    let status = 'PENDING_APPROVAL'
    let reads = 0
    const booking = () => ({ orderId: 'o-1', bookingRef: 'bkg_1', providerId: 'p', providerName: 'Open Inn', roomName: 'Double Bed',
      checkIn: '2099-01-15', checkOut: '2099-01-18', quantity: 1, total: { amount: 1000, currency: 'USD' }, status,
      paymentStatus: 'SUCCEEDED', returnPayoutStatus: null, reviewId: null, cancellationStatus: null })
    server.use(
      http.get(`${API_BASE_URL}${API_PATHS.bookings.mine}`, () =>
        HttpResponse.json({ pendingActive: [booking()], notReviewed: [], past: [] }),
      ),
      http.get(`${API_BASE_URL}/orders/:orderId`, () => {
        reads += 1
        return HttpResponse.json(booking())
      }),
    )
    const push = (notificationId, orderId) =>
      act(() => useNotificationStore.getState().addPushed({
        notificationId, kind: 'BOOKING', createdAt: '2099-01-01T00:00:00Z', readAt: null, booking: { orderId },
      }))
    renderTable()
    await screen.findByText('Open Inn')
    fireEvent.click(within(row('Open Inn')).getByRole('button', { name: /^View / }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Booking details' }))
    expect(await dialog.findByText('Waiting for receptionist approval')).toBeTruthy()

    status = 'CONFIRMED'
    push('n-1', 'o-1')
    expect(dialog.queryByRole('status')).toBeNull() // no "Loading booking…": the booking stays on screen
    expect(await dialog.findByText('Confirmed')).toBeTruthy()
    await waitFor(() => expect(screen.getAllByText('Confirmed')).toHaveLength(2)) // the row and the modal
    expect(reads).toBe(2)

    push('n-2', 'another-booking')
    await act(() => new Promise((resolve) => setTimeout(resolve, 50)))
    expect(reads).toBe(2)
  })

  it('lets the customer view every booking, also cancelled and reviewed ones', async () => {
    renderTable()
    await screen.findByText('Harborview Hostel')
    const names = screen.getAllByRole('button', { name: /^View / }).map((button) => button.getAttribute('aria-label'))
    expect(new Set(names).size).toBe(6) // one per booking, and each name says which stay
    expect(names[0]).toMatch(/^View Harborview Hostel, Single\/Twin Bed, \w+ \d+ – /)

    fireEvent.click(within(row('Ben Thanh Guesthouse')).getByRole('button', { name: /^View / }))
    const dialog = await screen.findByRole('dialog', { name: 'Booking details' })
    expect(await within(dialog).findByText('Cancelled')).toBeTruthy()
    expect(within(dialog).queryByRole('button', { name: 'Request cancellation' })).toBeNull()
  })

  it('names the View buttons apart for two rooms in the same hotel on the same dates', async () => {
    const booking = { orderId: 'o-1', bookingRef: 'bkg_1', providerId: 'p', providerName: 'Harborview Hostel', roomName: 'Double Bed',
      checkIn: '2099-01-15', checkOut: '2099-01-18', quantity: 1, total: { amount: 1000, currency: 'USD' }, status: 'CONFIRMED',
      returnPayoutStatus: null, cancellationStatus: null, reviewId: null }
    const other = { ...booking, orderId: 'o-2', bookingRef: 'bkg_2', roomName: 'Bunk Bed' }
    server.use(http.get(`${API_BASE_URL}${API_PATHS.bookings.mine}`, () => HttpResponse.json({ pendingActive: [booking, other], notReviewed: [], past: [] })))
    renderTable()
    expect(await screen.findByRole('button', { name: /^View Harborview Hostel, Double Bed, / })).toBeTruthy()
    expect(screen.getByRole('button', { name: /^View Harborview Hostel, Bunk Bed, / })).toBeTruthy()
  })

  it('"Write review" opens the review form for that booking', async () => {
    const router = renderTable()
    await screen.findByText('Saigon River Boutique')
    fireEvent.click(within(row('Saigon River Boutique')).getByRole('button', { name: 'Write review' }))
    expect(await screen.findByText('Review form')).toBeTruthy()
    expect(router.state.location.search).toBe('?bookingRef=bkg_mock_0003')
  })

  it('shows an error with a retry button when the list cannot load', async () => {
    server.use(http.get(`${API_BASE_URL}${API_PATHS.bookings.mine}`, () => HttpResponse.json({ code: 'INTERNAL', message: 'Boom.', details: [] }, { status: 500 })))
    renderTable()
    expect((await screen.findByRole('alert')).textContent).toContain('Boom.')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy()
  })
})

// The list is open, the token has expired and the service for a new one is busy once (Minh, PR #171).
describe.each([
  [503, 'AUTH_DEPENDENCY_UNAVAILABLE', {}],
  [429, 'AUTH_RATE_LIMITED', { 'Retry-After': '1' }],
])('the details modal while the service for a new token is busy (%i)', (status, code, headers) => {
  let refreshCalls
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] }) // only the clock: answers still come in real time
    refreshCalls = 0
    useAuthStore.getState().setSession({ accessToken: 'old-token', role: 'CUSTOMER' })
    server.use(
      http.get(`${API_BASE_URL}/orders/:orderId`, ({ request }) =>
        // With the new token, the normal mock answers.
        request.headers.get('Authorization') === 'Bearer old-token'
          ? HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })
          : undefined,
      ),
      http.post(`${API_BASE_URL}/auth/refresh`, () => {
        refreshCalls += 1
        if (refreshCalls === 1) return HttpResponse.json({ code, message: 'Busy' }, { status, headers })
        return HttpResponse.json({ accessToken: 'new-token', role: 'CUSTOMER' })
      }),
    )
  })
  afterEach(() => {
    cleanup()
    act(() => useAuthStore.getState().clearSession())
    resetBookingMocks()
    vi.useRealTimers()
  })

  const openDetails = async () => {
    fireEvent.click(within(row('Ben Thanh Guesthouse')).getByRole('button', { name: /^View(?: |$)/ }))
    return within(await screen.findByRole('dialog', { name: 'Booking details' }))
  }
  const waitForAnswer = () => act(() => new Promise((resolve) => setTimeout(resolve, 50)))

  it('does not ask again when it is opened a second time; only "Try again" does', async () => {
    renderTable()
    await screen.findByText('Ben Thanh Guesthouse')
    const first = await openDetails()
    await first.findByRole('alert')
    vi.setSystemTime(Date.now() + 2_000) // Retry-After is over
    fireEvent.click(first.getByRole('button', { name: 'Close' }))

    const second = await openDetails()
    await second.findByRole('alert')
    expect(refreshCalls).toBe(1)

    fireEvent.click(second.getByRole('button', { name: 'Try again' }))
    expect(await second.findByText('Cancelled')).toBeTruthy()
    expect(second.queryByRole('alert')).toBeNull()
    expect(refreshCalls).toBe(2)
  })

  if (status === 503) return // it has no Retry-After

  it('does not ask before Retry-After is over, also with "Try again"', async () => {
    renderTable()
    await screen.findByText('Ben Thanh Guesthouse')
    const details = await openDetails()
    fireEvent.click(await details.findByRole('button', { name: 'Try again' }))
    await waitForAnswer()
    expect(details.getByRole('alert')).toBeTruthy()
    expect(refreshCalls).toBe(1)

    vi.setSystemTime(Date.now() + 2_000)
    fireEvent.click(details.getByRole('button', { name: 'Try again' }))
    expect(await details.findByText('Cancelled')).toBeTruthy()
    await waitFor(() => expect(refreshCalls).toBe(2))
  })
})
