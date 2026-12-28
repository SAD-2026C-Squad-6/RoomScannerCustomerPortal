import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { MOCK_ACCOUNTS, MOCK_TICKETS, resetAuthMocks } from '../../../mocks/handlers/auth'
import { useAuthStore } from '../../../shared/state/authStore'
import { resetResendWaits } from '../hooks/useResendActivation'
import { readSsoQuery } from '../hooks/useSsoResult'
import { ActivationStatus, RegisterForm, SsoResult } from '..'
import { ResendActivation } from './ResendActivation'

// Create account, the emailed link and the Google result page, down to the MSW mocks.

function renderAt(element, url = '/page') {
  const router = createMemoryRouter([{ path: '/page', element }, { path: '/', element: <p>Home page</p> }], { initialEntries: [url] })
  render(<RouterProvider router={router} />)
  return router
}
const fill = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } })
const press = (name) => fireEvent.click(screen.getByRole('button', { name }))

async function fillPersonal(number) {
  await screen.findByRole('option', { name: 'Australia' })
  fill('Phone number', number)
  fill('Country of residence', 'AU')
  fill('Birthday', '1992-06-14')
}

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetAuthMocks()
  resetResendWaits()
  useAuthStore.getState().clearSession()
})
afterEach(cleanup)

describe('RegisterForm', () => {
  async function fillAll({ email = 'new@example.com', number = '412345678' } = {}) {
    await fillPersonal(number)
    fill('Email', email)
    fill('Password', MOCK_ACCOUNTS.password)
    fill('Repeat password', MOCK_ACCOUNTS.password)
  }

  it('shows every mistake at once without sending', async () => {
    renderAt(<RegisterForm />)
    press('Create account')
    expect(await screen.findByText(/^Please enter a valid email address/)).toBeTruthy()
    expect(screen.getByText('Use digits only, up to 12.')).toBeTruthy()
    expect(screen.getAllByText('Required.')).toHaveLength(2)
  })

  it('refuses a dot before the @, as the backend does', async () => {
    renderAt(<RegisterForm />)
    await fillAll({ email: 'john.doe@example.com' })
    press('Create account')
    expect(await screen.findByText(/^Please enter a valid email address/)).toBeTruthy()
  })

  it('tells the customer to check their email', async () => {
    renderAt(<RegisterForm />)
    await fillAll()
    press('Create account')
    expect((await screen.findByRole('status')).textContent).toContain('new@example.com')
    // The backend sends one email a minute, counted from the registration: the button opens after that minute.
    expect(screen.getByRole('button', { name: 'Send again in 60s' }).disabled).toBe(true)
    expect(screen.queryByLabelText('Email for the activation link')).toBeNull()
  })

  it('shows a taken email or phone under its field', async () => {
    renderAt(<RegisterForm />)
    await fillAll({ email: MOCK_ACCOUNTS.takenEmail })
    press('Create account')
    expect(await screen.findByText('This email is already registered.')).toBeTruthy()

    await fillAll({ number: MOCK_ACCOUNTS.takenPhone })
    press('Create account')
    expect(await screen.findByText('This phone number is already registered.')).toBeTruthy()
    expect(screen.getByLabelText('Email').value).toBe('new@example.com') // what was typed stays
  })

  it('keeps the form after 429 AUTH_RATE_LIMITED and blocks the button for the wait', async () => {
    renderAt(<RegisterForm />)
    await fillAll({ email: MOCK_ACCOUNTS.rateLimited })
    press('Create account')
    expect(await screen.findByText(/Too many attempts\. Try again in 0:30\./)).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Create account' }).disabled).toBe(true)
    expect(screen.getByLabelText('Email').value).toBe(MOCK_ACCOUNTS.rateLimited)
  })
})

describe('ActivationStatus', () => {
  it('activates only after the press, then takes the token out of the address bar', async () => {
    const router = renderAt(<ActivationStatus />, '/page?token=ok-1')
    expect(router.state.location.search).toBe('?token=ok-1')
    press('Activate account')
    expect((await screen.findByRole('status')).textContent).toBe('Your account is active. Sign in now.')
    expect(router.state.location.search).toBe('')
  })

  it('keeps the link after 429 AUTH_RATE_LIMITED and lets the customer press again after the wait', async () => {
    renderAt(<ActivationStatus />, `/page?token=${MOCK_TICKETS.activationRateLimited}`)
    press('Activate account')
    expect((await screen.findByText(/Too many attempts\. Try again in 0:30\./))).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Activate account' }).disabled).toBe(true)
    expect(screen.queryByText(/It may have worked/)).toBeNull()
  })

  it('explains a bad link and a link without a token', async () => {
    renderAt(<ActivationStatus />, `/page?token=${MOCK_TICKETS.activationInvalid}`)
    press('Activate account')
    expect((await screen.findByRole('alert')).textContent).toContain('invalid, expired, or already used')
    cleanup()
    renderAt(<ActivationStatus />)
    expect(screen.getByRole('alert').textContent).toContain('invalid, expired, or already used')
  })

  it('asks for a new link after a bad one', async () => {
    renderAt(<ActivationStatus />)
    fill('Email for the activation link', 'pending@example.com')
    press('Send the activation email again')
    expect((await screen.findByRole('status')).textContent).toContain('a new link is on its way')
    expect(screen.getByRole('button', { name: /^Send again in \d+s$/ }).disabled).toBe(true)
  })
})

describe('ResendActivation', () => {
  it('waits for Retry-After after 429, and keeps the old link after 503', async () => {
    renderAt(<ResendActivation email={MOCK_ACCOUNTS.rateLimited} />)
    press('Send the activation email again')
    expect((await screen.findByRole('alert')).textContent).toBe('Too many attempts.')
    expect(screen.getByRole('button', { name: /^Send again in (30|29)s$/ }).disabled).toBe(true)
    cleanup()
    resetResendWaits() // the 429 wait is for the whole browser; start again for the 503 case

    renderAt(<ResendActivation email="mail-down@example.com" />)
    press('Send the activation email again')
    expect((await screen.findByRole('alert')).textContent).toContain('Your last link still works')
    expect(screen.getByRole('button', { name: 'Send the activation email again' }).disabled).toBe(false)
  })

  it('shows a refused email under its field', async () => {
    renderAt(<ResendActivation email="not-an-email@x" />)
    press('Send the activation email again')
    expect(await screen.findByText('Enter the email you registered with.')).toBeTruthy()
  })
})

describe('SsoResult', () => {
  it('accepts only ticket + next, or one known error', () => {
    expect(readSsoQuery('?ticket=t&next=LOGIN')).toEqual({ ticket: 't', next: 'LOGIN' })
    for (const bad of ['', '?ticket=t', '?ticket=t&next=OTHER', '?ticket=t&next=LOGIN&error=SSO_FAILED', '?ticket=a&ticket=b', '?error=X']) {
      expect(readSsoQuery(bad).result.message).toContain('Start Google sign-in again')
    }
    expect(readSsoQuery('?error=SSO_ACCOUNT_CONFLICT').result.action).toBe('login')
  })

  it('signs in with a LOGIN ticket and goes home', async () => {
    renderAt(<SsoResult />, `/page?ticket=${MOCK_TICKETS.ssoLogin}&next=LOGIN`)
    expect(await screen.findByText('Home page')).toBeTruthy()
    expect(useAuthStore.getState().accessToken).not.toBeNull()
  })

  it('explains an account that cannot use Google', async () => {
    renderAt(<SsoResult />, `/page?ticket=${MOCK_TICKETS.ssoAccountUnavailable}&next=LOGIN`)
    expect((await screen.findByRole('alert')).textContent).toBe("This account can't sign in with Google.")
  })

  it('asks before it replaces a session, and sends the ticket only after the sign-out', async () => {
    useAuthStore.getState().setSession({ accessToken: 'other-account', role: 'CUSTOMER' })
    renderAt(<SsoResult />, `/page?ticket=${MOCK_TICKETS.ssoLogin}&next=LOGIN`)
    expect(screen.getByText(/You are signed in/)).toBeTruthy()
    expect(useAuthStore.getState().accessToken).toBe('other-account')
    press('Sign out and continue')
    expect(await screen.findByText('Home page')).toBeTruthy()
    expect(useAuthStore.getState().accessToken).toBe('mock-access-token')
  })

  it('keeps the ticket for a phone that can be corrected', async () => {
    renderAt(<SsoResult />, `/page?ticket=${MOCK_TICKETS.ssoNew}&next=REGISTER`)
    await fillPersonal(MOCK_ACCOUNTS.takenPhone)
    press('Create account')
    expect(await screen.findByText('This phone number is already registered.')).toBeTruthy()
    fill('Phone number', '412345678')
    press('Create account')
    expect(await screen.findByText('Home page')).toBeTruthy()
  })
})
