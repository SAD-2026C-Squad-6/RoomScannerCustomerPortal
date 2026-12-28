import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { useAuthStore } from '../../../shared/state/authStore'
import { LoginForm } from './LoginForm'

// Goes through all three layers: LoginForm (UI) → useLogin (hook) → authService (service)
// → httpClient → the MSW mock of POST /auth/login.

function renderLogin() {
  const router = createMemoryRouter(
    [
      { path: '/login', element: <LoginForm /> },
      { path: '/', element: <p>Home page</p> },
    ],
    { initialEntries: ['/login'] },
  )
  render(<RouterProvider router={router} />)
}

function submit(identifier, password) {
  fireEvent.change(screen.getByLabelText('Email or phone number'), { target: { value: identifier } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: password } })
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

describe('LoginForm', () => {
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

    // The wait comes from the server's Retry-After (900 s = the 15-minute lock in the mock), not a fixed text.
    expect((await screen.findByRole('alert')).textContent).toBe('Too many failed attempts. Try again in 15:00.')
    expect(useAuthStore.getState().accessToken).toBeNull()
    expect(screen.getByRole('button', { name: 'Sign in' }).disabled).toBe(true)
  })

  it('asks for the country code when the identifier is a phone number', async () => {
    renderLogin()
    expect(screen.queryByLabelText('Country calling code')).toBeNull()
    submit('912 345 678', 'Str0ng!pass')
    expect(await screen.findByText('Phone login needs country code.', { selector: '.text-danger' })).toBeTruthy()

    fireEvent.change(screen.getByLabelText('Country calling code'), { target: { value: '+84' } })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText('Home page')).toBeTruthy()
  })

  it('points at the phone, not at the connection, when the backend cannot read it', async () => {
    renderLogin()
    submit('1234567890123', 'Str0ng!pass') // 13 digits: longer than any phone number
    fireEvent.change(await screen.findByLabelText('Country calling code'), { target: { value: '+84' } })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText('Check the country code and phone number.', { selector: '.text-danger' })).toBeTruthy()
    expect(screen.queryByText("Can't reach RoomScanner. Try again.")).toBeNull()
  })
})
