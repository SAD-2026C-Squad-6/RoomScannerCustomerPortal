import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { http, HttpResponse } from 'msw'
import { MOCK_TICKETS, resetAuthMocks } from '../../mocks/handlers/auth'
import { server } from '../../mocks/server'
import { GoogleButton } from '../../modules/auth/ui/GoogleButton'
import { authService } from '../../modules/auth/services/authService'
import { SsoResultPage } from '../../pages/SsoResultPage'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { ROUTES } from '../../shared/config/routes'
import { resetProfileMocks } from '../../mocks/handlers/profile'
import { ProfilePage } from '../../pages/ProfilePage'
import { useAuthStore } from '../../shared/state/authStore'
import { RequireSignedIn } from '../security/guards'
import { AppLayout } from './AppLayout'

function renderApp(url) {
  const router = createMemoryRouter(
    [
      {
        element: <AppLayout />,
        children: [
          { path: ROUTES.home, element: <p>Home page</p> },
          { path: ROUTES.ssoResult, element: <SsoResultPage />, handle: { layout: 'account' } },
          { path: '/search', element: <p>Search page</p> },
          { path: '/register', element: <GoogleButton />, handle: { layout: 'account' } },
          { path: '/login', element: <p>Login page</p>, handle: { layout: 'account' } },
          { path: '/room', element: <p>Room page</p>, handle: { layout: 'task', back: { to: '/search', label: 'Back to Search' } } },
          { element: <RequireSignedIn />, children: [{ path: '/profile', element: <ProfilePage /> }] },
        ],
      },
    ],
    { initialEntries: [url] },
  )
  render(<RouterProvider router={router} />)
  return router
}
const signIn = (accessToken = 'mock-access-token', role = 'CUSTOMER') => useAuthStore.getState().setSession({ accessToken, role })

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetAuthMocks()
  resetProfileMocks()
  useAuthStore.getState().clearSession()
  useAuthStore.getState().setRestoring('done')
})
afterEach(cleanup)

describe('Google result under the sign-out screen', () => {
  it('requires a manual retry after the sign-out delay on the Google path', async () => {
    server.use(http.post(API_BASE_URL + API_PATHS.auth.logout, () =>
      new HttpResponse(null, { status: 503, headers: { 'Retry-After': '30' } })))
    signIn()
    renderApp('/register')
    fireEvent.click(screen.getByRole('button', { name: 'Sign out and continue with Google' }))
    expect((await screen.findByRole('button', { name: /Try again in/ })).disabled).toBe(true)
    expect(useAuthStore.getState().accessToken).not.toBeNull()
  })

  it('continues to Google exactly once after a recoverable sign-out failure on register', async () => {
    const start = vi.spyOn(authService, 'startGoogle').mockImplementation(() => {})
    let calls = 0
    server.use(http.post(API_BASE_URL + API_PATHS.auth.logout, () =>
      new HttpResponse(null, { status: ++calls === 1 ? 503 : 204 })))
    try {
      signIn()
      renderApp('/register')
      fireEvent.click(screen.getByRole('button', { name: 'Sign out and continue with Google' }))
      const retry = await screen.findByRole('button', { name: 'Try again' })
      expect(start).not.toHaveBeenCalled()
      fireEvent.click(retry)
      await waitFor(() => expect(start).toHaveBeenCalledTimes(1))
      expect(useAuthStore.getState().signOutTarget).toBeNull()
      expect(calls).toBe(2)
    } finally {
      start.mockRestore()
    }
  })

  it.each(['LOGIN', 'REGISTER'])('resumes %s after the customer retries a failed sign-out', async (purpose) => {
    const ticket = purpose === 'LOGIN' ? MOCK_TICKETS.ssoLogin : MOCK_TICKETS.ssoNew
    let calls = 0
    server.use(http.post(`${API_BASE_URL}${API_PATHS.auth.logout}`, () => {
      calls += 1
      return new HttpResponse(null, { status: calls === 1 ? 503 : 204 })
    }))
    signIn()
    renderApp(`${ROUTES.ssoResult}?ticket=${ticket}&next=${purpose}`)
    fireEvent.click(screen.getByRole('button', { name: 'Sign out and continue' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Try again' }))
    expect(await screen.findByText(purpose === 'LOGIN' ? 'Home page' : 'Create account')).toBeTruthy()
    expect(calls).toBe(2)
    expect(screen.queryByText('Login page')).toBeNull()
  })
})

describe('header', () => {
  it('shows a guest the public links and Sign in', () => {
    renderApp('/search')
    expect(screen.getByRole('link', { name: 'Events' })).toBeTruthy()
    expect(screen.queryByRole('link', { name: 'My bookings' })).toBeNull()
    expect(screen.getByRole('link', { name: 'Sign in' })).toBeTruthy()
  })

  it('shows a customer the membership, the unread count and the first letter of their email', async () => {
    signIn()
    renderApp('/search')
    expect(await screen.findByRole('link', { name: 'Membership: Standard' })).toBeTruthy()
    expect(await screen.findByRole('link', { name: 'Notifications, 1 unread' })).toBeTruthy() // the event notice needs Premium
    await waitFor(() => expect(screen.getByRole('button', { name: 'Account menu' }).textContent).toBe('L'))
  })

  it('shows a back link on task pages and only the logo on account pages', () => {
    renderApp('/room')
    expect(screen.getByRole('link', { name: '← Back to Search' })).toBeTruthy()
    expect(screen.queryByRole('navigation')).toBeNull()
    cleanup()
    renderApp('/login')
    expect(screen.getAllByRole('link')).toHaveLength(1)
  })

  it('hides the page when the sign-out did not finish', async () => {
    signIn('mock-access-token-logout-down')
    renderApp('/search')
    fireEvent.click(screen.getByRole('button', { name: 'Account menu' }))
    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }))
    expect((await screen.findByRole('alert')).textContent).toContain("Sign-out didn't finish. Try again.")
    expect(screen.getByText('Search page').closest('[hidden]')).not.toBeNull()
  })
})

describe('guard', () => {
  it('waits for the session to be restored before it asks to sign in', async () => {
    useAuthStore.getState().setRestoring('pending')
    const router = renderApp('/profile')
    expect(screen.getByText('Restoring your session…')).toBeTruthy()
    expect(router.state.location.pathname).toBe('/profile')
    useAuthStore.getState().setRestoring('done')
    expect(await screen.findByText('Login page')).toBeTruthy()
    expect(router.state.location.state).toEqual({ from: '/profile' })
  })
})

describe('profile page', () => {
  it('saves only a changed field, and Cancel brings the saved values back', async () => {
    signIn()
    renderApp('/profile')
    const phone = await screen.findByLabelText('Phone number')
    const save = screen.getByRole('button', { name: 'Save changes' })
    expect(save.disabled).toBe(true)

    fireEvent.change(phone, { target: { value: '12ab' } })
    fireEvent.click(save)
    expect(await screen.findByText('Use digits only, up to 12.')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(phone.value).toBe('912345678')

    fireEvent.change(phone, { target: { value: '987654321' } })
    fireEvent.click(save)
    expect(await screen.findByText('Profile saved')).toBeTruthy()
    expect(phone.value).toBe('987654321')
  })

  it('refuses a picture of the wrong type or size before it is sent', async () => {
    signIn()
    renderApp('/profile')
    const choose = (file) => fireEvent.change(screen.getByLabelText('Choose a photo'), { target: { files: [file] } })
    choose(new File(['x'], 'a.gif', { type: 'image/gif' }))
    expect(await screen.findByText('Use a JPEG or PNG image.')).toBeTruthy()
    choose(new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'a.png', { type: 'image/png' }))
    expect(await screen.findByText('The image must be 5 MiB or smaller.')).toBeTruthy()
  })
})
