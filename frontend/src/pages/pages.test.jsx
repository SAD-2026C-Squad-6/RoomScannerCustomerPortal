import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { server } from '../mocks/server'
import { API_BASE_URL, API_PATHS } from '../shared/config/apiPaths'
import { ROUTES, toProvider, toRoom } from '../shared/config/routes'
import { useAuthStore } from '../shared/state/authStore'
import { LoginPage } from './LoginPage'
import { ProviderPage } from './ProviderPage'
import { RoomDetailPage } from './RoomDetailPage'

// Pages compose modules: each page reads the ids from the URL and passes them down as props.

function renderAt(path, element, url) {
  const router = createMemoryRouter([{ path, element }], { initialEntries: [url] })
  render(<RouterProvider router={router} />)
}

describe('pages that compose two modules', () => {
  afterEach(cleanup)

  it('room detail: Room details + Booking panel, with the real price of the room from the URL', async () => {
    const link = `${toRoom('mock-harborview-hostel', 'mock-harborview-hostel-2')}?cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18`
    renderAt(ROUTES.room, <RoomDetailPage />, link)
    expect((await screen.findByRole('heading', { level: 1 })).textContent).toBe('Double Bed')
    const panel = screen.getByRole('complementary', { name: 'Booking panel' })
    expect(panel.textContent).toContain('$123 / night')
    expect(screen.getByLabelText('Check-in date').value).toBe('2099-01-15') // the searched dates
    // 2 rooms are left: the counter stops at 2.
    fireEvent.click(screen.getByRole('button', { name: 'Increase rooms' }))
    expect(screen.getByRole('button', { name: 'Increase rooms' }).disabled).toBe(true)
  })

  // Team 11's quote has no names, and the backend looks them up in this city first.
  it('room detail: the order has the city of the search in the link', async () => {
    let sent
    server.use(
      http.post(`${API_BASE_URL}${API_PATHS.orders.create}`, async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ code: 'PARTNER_TIMEOUT', message: 'x', details: [] }, { status: 504 })
      }),
    )
    useAuthStore.getState().setSession({ accessToken: 't', role: 'CUSTOMER' })
    const link = `${toRoom('mock-harborview-hostel', 'mock-hv-twin')}?cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18`
    renderAt(ROUTES.room, <RoomDetailPage />, link)
    fireEvent.change(await screen.findByLabelText('Guest name'), { target: { value: 'Lan Tran' } })
    fireEvent.click(screen.getByRole('button', { name: 'Request booking' }))
    await screen.findByRole('alert')
    expect(sent.cityId).toBe('AU-SYD')
    useAuthStore.getState().clearSession()
  })

  it('room detail: shows a price with cents, and the total for 3 nights', async () => {
    const link = `${toRoom('mock-henry-suites', 'mock-henry-suites-1')}?cityId=VN-HCM&checkIn=2099-01-15&checkOut=2099-01-18`
    renderAt(ROUTES.room, <RoomDetailPage />, link)
    const panel = await screen.findByRole('complementary', { name: 'Booking panel' })
    expect(panel.textContent).toContain('$82.50 / night')
    expect(panel.textContent).toContain('$247.50')
  })
})

// The hotel name is not in the link: the search page sends it along in the router's state (see ProviderDetails).
describe('signing in from a page that shows a hotel', () => {
  const SEARCH = '?cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18'
  const HOTEL = { name: 'Harborview Hostel', subtitle: 'Motel/Hostel · Sydney, Australia' }

  // Opens the page as a guest who comes from the search page.
  function renderAsGuest(pathname) {
    const router = createMemoryRouter(
      [
        { path: ROUTES.provider, element: <ProviderPage /> },
        { path: ROUTES.room, element: <RoomDetailPage /> },
        { path: ROUTES.login, element: <LoginPage /> },
      ],
      { initialEntries: [{ pathname, search: SEARCH, state: HOTEL }] },
    )
    render(<RouterProvider router={router} />)
  }

  function submitLogin() {
    fireEvent.change(screen.getByLabelText('Email or phone number'), { target: { value: 'liv.parker@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Str0ng!pass' } })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
  }

  const signOut = () => useAuthStore.getState().clearSession()
  beforeEach(signOut)
  afterEach(() => {
    cleanup()
    signOut()
  })

  it('provider page: still shows the hotel afterwards, now with its ratings', async () => {
    renderAsGuest(toProvider('mock-harborview-hostel'))
    fireEvent.click(screen.getByRole('link', { name: 'Sign in to see ratings' }))
    submitLogin()

    expect(await screen.findByText('(128 reviews)')).toBeTruthy()
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(HOTEL.name)
    expect(screen.getByText(HOTEL.subtitle)).toBeTruthy()
  })

  it('room page: still shows the hotel afterwards, and so does the provider page behind it', async () => {
    renderAsGuest(toRoom('mock-harborview-hostel', 'mock-harborview-hostel-2'))
    fireEvent.click(await screen.findByRole('button', { name: 'Request booking' }))
    submitLogin()

    expect(await screen.findByText(`${HOTEL.name} · ${HOTEL.subtitle}`)).toBeTruthy()
    fireEvent.click(screen.getByRole('link', { name: /Back to Provider/ }))
    expect(await screen.findByRole('heading', { level: 1, name: HOTEL.name })).toBeTruthy()
  })
})
