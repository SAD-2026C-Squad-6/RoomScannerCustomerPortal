import { cleanup, render, screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { server } from '../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { useAuthStore } from '../../shared/state/authStore'
import { RequireAdmin, RequireSignedIn } from './guards'

// The route guards (PR #108 review). They only decide what is shown; the backend checks every request again.

function renderAt(url) {
  const router = createMemoryRouter(
    [
      { element: <RequireSignedIn />, children: [{ path: '/mine', element: <p>Customer page</p> }] },
      { element: <RequireAdmin />, children: [{ path: '/admin', element: <p>Admin page</p> }] },
      { path: '/', element: <p>Home page</p> },
      { path: '/login', element: <p>Sign-in page</p> },
    ],
    { initialEntries: [url] },
  )
  render(<RouterProvider router={router} />)
  return router
}

beforeEach(() => {
  useAuthStore.getState().clearSession()
  useAuthStore.getState().setRestoring('done')
})
afterEach(cleanup)

describe('RequireAdmin', () => {
  it.each([
    ['a guest', null],
    ['a customer', 'CUSTOMER'],
  ])('sends %s home', (_, role) => {
    if (role) useAuthStore.getState().setSession({ accessToken: 't', role })
    const router = renderAt('/admin')
    expect(screen.getByText('Home page')).toBeTruthy()
    expect(router.state.location.pathname).toBe('/')
  })

  it('lets an admin in', () => {
    useAuthStore.getState().setSession({ accessToken: 't', role: 'ADMIN' })
    renderAt('/admin')
    expect(screen.getByText('Admin page')).toBeTruthy()
  })
})

describe('RequireSignedIn', () => {
  it('sends a guest to sign in, remembering the page', () => {
    const router = renderAt('/mine')
    expect(screen.getByText('Sign-in page')).toBeTruthy()
    expect(router.state.location.state).toEqual({ from: '/mine' })
  })

  it('waits while the session is being restored', () => {
    useAuthStore.getState().setRestoring('pending')
    renderAt('/mine')
    expect(screen.getByRole('status').textContent).toBe('Restoring your session…')
  })

  it('when the session cannot be checked, offers a retry instead of the sign-in page', async () => {
    server.use(http.post(`${API_BASE_URL}${API_PATHS.auth.refresh}`, () => HttpResponse.json({ accessToken: 'back', role: 'CUSTOMER' })))
    useAuthStore.getState().setRestoring('failed')
    renderAt('/mine')
    expect(screen.getByRole('alert').textContent).toContain("Can't check your session right now.")
    screen.getByRole('button', { name: 'Try again' }).click()
    expect(await screen.findByText('Customer page')).toBeTruthy()
  })
})
