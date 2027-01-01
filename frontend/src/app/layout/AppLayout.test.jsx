import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { resetNotificationMocks } from '../../mocks/handlers/notifications'
import { resetProfileMocks } from '../../mocks/handlers/profile'
import { server } from '../../mocks/server'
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
          { path: '/search', element: <p>Search page</p> },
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
  resetProfileMocks()
  resetNotificationMocks()
  useAuthStore.getState().clearSession()
  useAuthStore.getState().setRestoring('done')
})
afterEach(cleanup)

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
    // One unread, and the live notice of the mock socket. The event notice needs Premium.
    expect(await screen.findByRole('link', { name: 'Notifications, 2 unread' })).toBeTruthy()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Account menu' }).textContent).toBe('L'))
  })

  it('reads the membership again when the customer comes back to the tab', async () => {
    signIn()
    renderApp('/search')
    expect(await screen.findByRole('link', { name: 'Membership: Standard' })).toBeTruthy()
    server.use(http.get('*/api/subscriptions/me', () => HttpResponse.json({ membershipTier: 'PREMIUM', activeTo: '2027-12-27' })))
    document.dispatchEvent(new Event('visibilitychange'))
    expect(await screen.findByRole('link', { name: /Membership: Premium/ })).toBeTruthy()
  })

  it('shows a live notice, and takes it away while signing out', async () => {
    signIn('mock-access-token-logout-down')
    renderApp('/search')
    expect(await screen.findByText('Harborview Hostel confirmed your booking.')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Account menu' }))
    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }))
    await waitFor(() => expect(screen.queryByText('Harborview Hostel confirmed your booking.')).toBeNull())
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
