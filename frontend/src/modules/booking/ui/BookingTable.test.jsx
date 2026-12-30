import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { resetBookingMocks } from '../../../mocks/handlers/booking'
import { server } from '../../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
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
