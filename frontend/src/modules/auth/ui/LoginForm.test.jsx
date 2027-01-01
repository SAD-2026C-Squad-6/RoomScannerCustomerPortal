import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from '../../../shared/state/authStore'
import { resetResendWaits, startResendWait } from '../hooks/useResendActivation'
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
    resetResendWaits()
  })
  afterEach(() => {
    cleanup()
    vi.restoreAllMocks()
  })

  it('stores the session and leaves the page after a successful login', async () => {
    renderLogin()
    submit('liv.parker@example.com', 'Str0ng!pass')

    expect(await screen.findByText('Home page')).toBeTruthy()
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'mock-access-token', role: 'CUSTOMER' })
  })

  it('offers a new activation link to an account that is not activated yet', async () => {
    renderLogin()
    submit('pending@example.com', 'Str0ng!pass')
    expect((await screen.findByRole('alert')).textContent).toContain('not activated')
    expect(screen.getByLabelText('Email for the activation link').value).toBe('pending@example.com')
    fireEvent.click(screen.getByRole('button', { name: 'Send the activation email again' }))
    expect((await screen.findByRole('status')).textContent).toContain('a new link is on its way')
  })

  it('offers it only for that answer', async () => {
    renderLogin()
    submit('liv.parker@example.com', 'wrong-password')
    expect(await screen.findByRole('alert')).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Send the activation email again' })).toBeNull()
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

    fireEvent.change(screen.getByLabelText('Country calling code'), { target: { value: 'VN' } })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText('Home page')).toBeTruthy()
  })

  describe('the activation email wait', () => {
    const resendButton = () => screen.getByRole('button', { name: /Send (the activation email )?again/ })
    const resendField = () => screen.getByLabelText('Email for the activation link')

    it('keeps the wait after a 429 while the sign-in field changes, for every address', async () => {
      renderLogin()
      submit('pending@example.com', 'Str0ng!pass')
      fireEvent.change(await screen.findByLabelText('Email for the activation link'), { target: { value: 'rate-limited@example.com' } })
      fireEvent.click(resendButton())
      expect((await screen.findByText('Too many attempts.')).textContent).toBeTruthy()
      expect(resendButton().textContent).toBe('Send again in 30s')

      fireEvent.change(screen.getByLabelText('Email or phone number'), { target: { value: 'pending@example.co' } })
      expect(resendButton().disabled).toBe(true)
      fireEvent.change(resendField(), { target: { value: 'pending@example.com' } })
      expect(resendButton().disabled).toBe(true) // the limit is for this browser, not for one address
    })

    it('keeps the minute after a 202 when the same account signs in again', async () => {
      renderLogin()
      submit('pending@example.com', 'Str0ng!pass')
      fireEvent.click(await screen.findByRole('button', { name: 'Send the activation email again' }))
      expect((await screen.findByRole('status')).textContent).toContain('a new link is on its way')

      fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
      expect(screen.getByLabelText('Email for the activation link')).toBeTruthy() // not taken away while signing in
      await screen.findByRole('button', { name: 'Sign in' })
      expect(resendButton().textContent).toBe('Send again in 60s')
      expect(resendButton().disabled).toBe(true)
    })

    it('keeps the first minute after registering when the customer goes back to sign in', async () => {
      startResendWait('Pending@Example.com ') // what a successful registration records
      renderLogin()
      submit('pending@example.com', 'Str0ng!pass')
      await screen.findByLabelText('Email for the activation link')
      expect(resendButton().textContent).toMatch(/^Send again in (60|59)s$/)
      expect(resendButton().disabled).toBe(true)
    })

    it('offers the address that was signed in with, not what is typed afterwards', async () => {
      renderLogin()
      submit('pending@example.com', 'Str0ng!pass')
      await screen.findByLabelText('Email for the activation link')
      fireEvent.change(screen.getByLabelText('Email or phone number'), { target: { value: 'someone@example.com' } })
      expect(resendField().value).toBe('pending@example.com')
    })

    it('sends again once the wait is over', async () => {
      renderLogin()
      submit('pending@example.com', 'Str0ng!pass')
      fireEvent.click(await screen.findByRole('button', { name: 'Send the activation email again' }))
      await screen.findByRole('status')
      expect(resendButton().disabled).toBe(true)

      const later = Date.now() + 61_000
      vi.spyOn(Date, 'now').mockReturnValue(later)
      fireEvent(document, new Event('visibilitychange'))
      expect(resendButton().textContent).toBe('Send the activation email again')
      expect(resendButton().disabled).toBe(false)
      fireEvent.click(resendButton())
      expect(await screen.findByText('Send again in 60s')).toBeTruthy()
    })
  })

  it('points at the phone, not at the connection, when the backend cannot read it', async () => {
    renderLogin()
    submit('1234567890123', 'Str0ng!pass') // 13 digits: longer than any phone number
    fireEvent.change(await screen.findByLabelText('Country calling code'), { target: { value: 'VN' } })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText('Check the country code and phone number.', { selector: '.text-danger' })).toBeTruthy()
    expect(screen.queryByText("Can't reach RoomScanner. Try again.")).toBeNull()
  })
})
