import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { useAuthStore } from '../../../shared/state/authStore'
import { LoginPage } from './LoginPage'

// Goes through all three layers: LoginPage (UI) → useLogin (hook) → authService (service)
// → httpClient → the MSW mock of POST /auth/login.

function renderLogin() {
  const router = createMemoryRouter(
    [
      { path: '/login', element: <LoginPage /> },
      { path: '/', element: <p>Home page</p> },
    ],
    { initialEntries: ['/login'] },
  )
  render(<RouterProvider router={router} />)
}

function submit(identifier, password) {
  fireEvent.change(screen.getByLabelText('Email or phone'), { target: { value: identifier } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: password } })
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

describe('LoginPage', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    useAuthStore.getState().clearSession()
  })
  afterEach(cleanup)

  it('stores the session and leaves the page after a successful login', async () => {
    renderLogin()
    submit('liv.parker@example.com', 'Str0ng!pass')

    expect(await screen.findByText('Home page')).toBeTruthy()
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'mock-access-token', role: 'CUSTOMER' })
  })

  it('shows the lockout message on 423', async () => {
    renderLogin()
    submit('locked@example.com', 'whatever')

    expect((await screen.findByRole('alert')).textContent).toMatch(/Too many failed attempts/)
    expect(useAuthStore.getState().accessToken).toBeNull()
  })
})
