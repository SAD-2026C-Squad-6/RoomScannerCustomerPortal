import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { server } from '../../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { useAuthStore } from '../../../shared/state/authStore'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { BookingPanel } from './BookingPanel'

// UI → useBookingForm / useBookingQuote → bookingQuoteService → httpClient → the MSW mock of POST /orders.

const PRICE = { amount: 7800, currency: 'USD' }
const ROOM_LINK = '/rooms/mock-hv-twin?cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18'

function renderPanel(props = {}) {
  const router = createMemoryRouter(
    [
      { path: '/rooms/:roomId', element: <BookingPanel providerId="mock-harborview-hostel" roomId="mock-hv-twin" pricePerNight={PRICE} {...props} /> },
      { path: '/login', element: <p>Login page</p> },
      { path: '/payment', element: <p>Payment page</p> },
    ],
    { initialEntries: [ROOM_LINK] },
  )
  render(<RouterProvider router={router} />)
}

const signIn = () => useAuthStore.getState().setSession({ accessToken: 't', role: 'CUSTOMER' })
const enterGuestName = (name = 'Trần Thị Lan') => fireEvent.change(screen.getByLabelText('Guest name'), { target: { value: name } })

describe('BookingPanel', () => {
  beforeEach(() => {
    useAuthStore.getState().clearSession()
    useBookingDraftStore.getState().clearDraft()
    sessionStorage.clear()
  })
  afterEach(() => {
    cleanup()
    vi.restoreAllMocks()
  })

  it('opens on a 3-night stay and estimates the total from the price per night', () => {
    renderPanel()
    expect(screen.getByText('$78 / night')).toBeTruthy()
    expect(screen.getByText('Estimated total (3 nights)')).toBeTruthy()
    expect(screen.getByText('$234')).toBeTruthy()
  })

  it('multiplies the estimate by the number of rooms', () => {
    renderPanel()
    fireEvent.click(screen.getByRole('button', { name: 'Increase rooms' }))
    expect(screen.getByText('$468')).toBeTruthy()
  })

  it('blocks the request while rooms exceed adults + children', () => {
    renderPanel()
    fireEvent.click(screen.getByRole('button', { name: 'Increase rooms' }))
    fireEvent.click(screen.getByRole('button', { name: 'Increase rooms' }))
    expect(screen.getByText('Rooms must not exceed adults + children.').className).toContain('text-danger')
    expect(screen.getByRole('button', { name: 'Request booking' }).disabled).toBe(true)
    fireEvent.click(screen.getByRole('button', { name: 'Increase children' }))
    expect(screen.getByRole('button', { name: 'Request booking' }).disabled).toBe(false)
  })

  it('does not let the rooms go above what is left', () => {
    renderPanel({ maxRooms: 1 })
    expect(screen.getByRole('button', { name: 'Increase rooms' }).disabled).toBe(true)
  })

  it('opens with the searched dates, and limits the rooms only for those', () => {
    renderPanel({ checkIn: '2099-01-15', checkOut: '2099-01-17', maxRooms: 1 })
    expect(screen.getByLabelText('Check-in date').value).toBe('2099-01-15')
    expect(screen.getByText('Estimated total (2 nights)')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Increase rooms' }).disabled).toBe(true)

    // Other dates: more rooms may be free, so the customer can ask for 2.
    fireEvent.change(screen.getByLabelText('Check-out date'), { target: { value: '2099-01-18' } })
    fireEvent.click(screen.getByRole('button', { name: 'Increase rooms' }))
    expect(screen.getByRole('button', { name: 'Request booking' }).disabled).toBe(false)

    // Back to the searched dates: 2 is too many again.
    fireEvent.change(screen.getByLabelText('Check-out date'), { target: { value: '2099-01-17' } })
    expect(screen.getByText('Only 1 room is left.')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Request booking' }).disabled).toBe(true)
  })

  it('blocks check-out on or before check-in', () => {
    renderPanel()
    const checkIn = screen.getByLabelText('Check-in date').value
    fireEvent.change(screen.getByLabelText('Check-out date'), { target: { value: checkIn } })
    expect(screen.getByText('Check-out must be after check-in.')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Request booking' }).disabled).toBe(true)
  })

  it('sends a guest to sign in first', async () => {
    renderPanel()
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    expect(await screen.findByText('Login page')).toBeTruthy()
  })

  it('requests the quote, shows the held price, saves the draft and continues to payment', async () => {
    signIn()
    renderPanel()
    enterGuestName()
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))

    expect(await screen.findByText('Price held for 15:00')).toBeTruthy()
    expect(screen.getByText('Total (3 nights)')).toBeTruthy()
    const draft = useBookingDraftStore.getState().draft
    expect(draft).toMatchObject({ providerName: 'Harborview Hostel', roomName: 'Single/Twin Bed', nights: 3, total: { amount: 23400, currency: 'USD' } })
    expect(draft.orderId).toMatch(/^mock-order-/)
    expect(draft.roomLink).toBe(ROOM_LINK) // for "Back to room" on the payment page
    expect(Object.values(draft)).not.toContain(undefined) // every field of the store is filled

    fireEvent.click(screen.getByRole('button', { name: 'Continue to payment' }))
    expect(await screen.findByText('Payment page')).toBeTruthy()
  })

  it('shows the time left every second, but tells a screen reader only once until when', async () => {
    signIn()
    renderPanel()
    enterGuestName()
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    const timer = await screen.findByRole('timer')
    expect(timer.textContent).toBe('Price held for 15:00')
    const status = screen.getByText(/^Price held until \d+:\d\d [AP]M$/)
    expect(status.getAttribute('role')).toBe('status')
    const spoken = status.textContent

    await waitFor(() => expect(timer.textContent).toBe('Price held for 14:58'), { timeout: 4000 })
    expect(screen.getByText(/^Price held until/)).toBe(status)
    expect(status.textContent).toBe(spoken)
  })

  // A screen reader only announces a change inside a status it already knows.
  it('has an empty status from the start, and writes the start and the end of the hold into that same one', async () => {
    signIn()
    renderPanel()
    enterGuestName()
    const holdStatus = () => document.querySelector('p[role="status"]') // the counters (rooms, adults) are an <output>, also a status
    const status = holdStatus()
    expect(status.textContent).toBe('')

    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    await screen.findByRole('timer')
    expect(holdStatus()).toBe(status)
    expect(status.textContent).toMatch(/^Price held until/)

    const later = Date.now() + 16 * 60 * 1000 // the hold is 15 minutes
    vi.spyOn(Date, 'now').mockReturnValue(later)
    await waitFor(() => expect(status.textContent).toBe('The price hold has expired. Request your booking again.'), { timeout: 3000 })
    expect(holdStatus()).toBe(status)
    expect(screen.queryByRole('timer')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Continue to payment' })).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: 'Increase adults' }))
    expect(holdStatus()).toBe(status)
    expect(status.textContent).toBe('')
  })

  // The new price is often held until the same minute: without the empty status in between, nothing would be read out.
  it('empties the status while a new price is asked for, so the new hold is read out too', async () => {
    signIn()
    renderPanel()
    enterGuestName()
    const status = document.querySelector('p[role="status"]')
    const request = screen.getByRole('button', { name: 'Request booking' })
    fireEvent.click(request)
    await screen.findByRole('timer')
    expect(status.textContent).toMatch(/^Price held until/)

    fireEvent.click(request)
    expect(request.textContent).toBe('Requesting…')
    expect(status.textContent).toBe('')
    await waitFor(() => expect(status.textContent).toMatch(/^Price held until/))
  })

  it('drops the held price when the form changes afterwards', async () => {
    signIn()
    renderPanel()
    enterGuestName()
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    await screen.findByText('Price held for 15:00')
    fireEvent.click(screen.getByRole('button', { name: 'Increase adults' }))
    expect(screen.queryByText('Price held for 15:00')).toBeNull()
  })

  // Team 11's receptionist sees the name and searches by it, and it can be somebody else than the customer.
  it.each(['', '   ', '12345'])('asks for the name of the guest before it requests anything (%j)', async (name) => {
    const requests = vi.fn()
    server.events.on('request:start', requests)
    signIn()
    renderPanel()
    enterGuestName('Lan')
    enterGuestName(name)
    expect(screen.queryByText('Enter the name of the guest who checks in.')).toBeNull() // not before the click

    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    const input = screen.getByLabelText('Guest name')
    expect(screen.getByText('Enter the name of the guest who checks in.').id).toBe(input.getAttribute('aria-describedby'))
    expect(input.getAttribute('aria-invalid')).toBe('true')
    expect(document.activeElement).toBe(input)
    expect(screen.getByRole('button', { name: 'Request booking' }).disabled).toBe(false)
    expect(requests).not.toHaveBeenCalled()
    server.events.removeAllListeners('request:start')

    enterGuestName('Lan')
    expect(screen.queryByText('Enter the name of the guest who checks in.')).toBeNull()
  })

  it('sends the name of the guest without the spaces around it', async () => {
    let sent
    server.use(
      http.post(`${API_BASE_URL}${API_PATHS.orders.create}`, async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ code: 'PARTNER_TIMEOUT', message: 'x', details: [] }, { status: 504 })
      }),
    )
    signIn()
    renderPanel()
    enterGuestName('  Trần Thị Lan ')
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    await screen.findByRole('alert')
    expect(sent.guestName).toBe('Trần Thị Lan')
  })

  it('drops the held price when the name of the guest changes, as the order has the old one', async () => {
    signIn()
    renderPanel()
    enterGuestName()
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    await screen.findByText('Price held for 15:00')
    enterGuestName('Liv Parker')
    expect(screen.queryByText('Price held for 15:00')).toBeNull()
  })

  it('shows the "no longer available" error from the backend', async () => {
    signIn()
    renderPanel({ providerId: 'mock-bondi-coast-suites', roomId: 'mock-bc-double' })
    enterGuestName()
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    await waitFor(() => expect(screen.getByRole('alert').textContent).toBe('These rooms are no longer available for your dates.'))
    expect(screen.queryByText(/Price held/)).toBeNull()
  })

  it('shows a plain message when the hotel cannot be reached (502 PARTNER_UNAVAILABLE)', async () => {
    server.use(
      http.post(`${API_BASE_URL}${API_PATHS.orders.create}`, () =>
        HttpResponse.json({ code: 'PARTNER_UNAVAILABLE', message: 'Provider Portal call failed.', details: [] }, { status: 502 }),
      ),
    )
    signIn()
    renderPanel()
    enterGuestName()
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    await waitFor(() => expect(screen.getByRole('alert').textContent).toBe('The hotel cannot be reached right now. Please try again in a moment.'))
  })
})
