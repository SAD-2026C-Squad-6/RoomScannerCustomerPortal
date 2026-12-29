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
import { useAuthStore } from '../../shared/state/authStore'
import { AppLayout } from './AppLayout'

function renderApp(url) {
  const router = createMemoryRouter(
    [
      {
        element: <AppLayout />,
        children: [
          { path: ROUTES.home, element: <p>Home page</p> },
          { path: ROUTES.ssoResult, element: <SsoResultPage />, handle: { layout: 'account' } },
          { path: '/register', element: <GoogleButton />, handle: { layout: 'account' } },
          { path: '/login', element: <p>Login page</p>, handle: { layout: 'account' } },
        ],
      },
    ],
    { initialEntries: [url] },
  )
  render(<RouterProvider router={router} />)
}
const signIn = () => useAuthStore.getState().setSession({ accessToken: 'mock-access-token', role: 'CUSTOMER' })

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
