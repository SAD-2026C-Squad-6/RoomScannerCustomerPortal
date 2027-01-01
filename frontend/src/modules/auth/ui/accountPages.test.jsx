import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { http, HttpResponse } from 'msw'
import { server } from '../../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { MOCK_ACCOUNTS, MOCK_TICKETS, resetAuthMocks } from '../../../mocks/handlers/auth'
import { useAuthStore } from '../../../shared/state/authStore'
import { resetResendWaits, useResendWaits } from '../hooks/useResendActivation'
import { restoreSession } from '../../../shared/http/session'
import { captureSsoArrival, resumeGoogleRestart, markGoogleRestart } from '../../../shared/http/ssoArrival'
import { GoogleButton } from './GoogleButton'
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
afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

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
    // Kept for the tab, not in the panel: "Back to sign in" must not open the button early (PR #195 review).
    expect(useResendWaits.getState().sent['new@example.com']).toBeTruthy()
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
  const RESEND = `${API_BASE_URL}${API_PATHS.auth.activationResend}`

  it('shows an answer only under the address it was for', async () => {
    let release
    let arrived
    const requestArrived = new Promise((resolve) => (arrived = resolve))
    server.use(http.post(RESEND, async () => {
      await new Promise((resolve) => {
        release = resolve
        arrived()
      })
      return new HttpResponse(null, { status: 202 })
    }))
    renderAt(<ResendActivation email="first@example.com" />)
    press('Send the activation email again')
    await requestArrived
    fill('Email for the activation link', 'second@example.com')
    release()

    await screen.findByRole('button', { name: 'Send the activation email again' }) // the answer has come
    expect(screen.queryByText(/a new link is on its way/)).toBeNull()
    expect(screen.getByRole('button', { name: 'Send the activation email again' }).disabled).toBe(false)

    fill('Email for the activation link', 'First@example.com')
    expect(screen.getByText(/a new link is on its way/)).toBeTruthy()
    expect(screen.getByRole('button', { name: /^Send again in (60|59)s$/ }).disabled).toBe(true)
  })

  it('opens again at once when the wait ended while the form was away', async () => {
    renderAt(<ResendActivation email="pending@example.com" />)
    press('Send the activation email again')
    expect(await screen.findByRole('button', { name: /^Send again in (60|59)s$/ })).toBeTruthy()
    cleanup()

    vi.spyOn(Date, 'now').mockReturnValue(Date.now() + 61_000)
    renderAt(<ResendActivation email="pending@example.com" />)
    // The first render already knows the minute is over, before any tick.
    expect(screen.getByRole('button', { name: 'Send the activation email again' }).disabled).toBe(false)
  })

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
  it('captures a full-page result once before restoration and preserves history state', () => {
    window.history.replaceState({ idx: 1 }, '', '/auth/sso/result?ticket=one&next=LOGIN#ignored')
    expect(captureSsoArrival(window)).toBe('?ticket=one&next=LOGIN')
    expect(window.location.href).toBe('http://localhost:3000/auth/sso/result')
    expect(window.history.state).toEqual({ idx: 1 })
    expect(captureSsoArrival(window)).toBe('')
    window.history.replaceState({}, '', '/activate?token=other')
    expect(captureSsoArrival(window)).toBe('')
    expect(window.location.search).toBe('?token=other')
  })

  it('does not navigate directly to Google when a session already exists', () => {
    useAuthStore.getState().setSession({ accessToken: 'current', role: 'CUSTOMER' })
    renderAt(<GoogleButton />)
    expect(screen.getByRole('button', { name: 'Sign out and continue with Google' }).type).toBe('button')
    expect(screen.queryByRole('link')).toBeNull()
  })

  it('keeps the ticket unspent when the session could not be checked', async () => {
    useAuthStore.getState().setRestoring('failed')
    try {
      renderAt(<SsoResult />, `/page?ticket=${MOCK_TICKETS.ssoLogin}&next=LOGIN`)
      expect((await screen.findByRole('alert')).textContent).toContain("couldn't check")
      expect(useAuthStore.getState().accessToken).toBeNull()
    } finally {
      cleanup()
      useAuthStore.getState().setRestoring('done')
    }
  })

  it('skips restore only on the next Google return in the same tab', () => {
    const other = { sessionStorage: { getItem: () => null } }
    expect(markGoogleRestart(window)).toBe(true)
    expect(resumeGoogleRestart(other, '?ticket=fresh&next=LOGIN')).toBe(false)
    expect(resumeGoogleRestart(window, '?ticket=fresh&next=LOGIN')).toBe(true)
    expect(resumeGoogleRestart(window, '?ticket=another&next=LOGIN')).toBe(false)
    expect(markGoogleRestart(window)).toBe(true)
    expect(resumeGoogleRestart(window, '')).toBe(false)
    expect(resumeGoogleRestart(window, '?ticket=later&next=LOGIN')).toBe(false)
  })

  it('keeps manual restart after cancellation and accepts the next fresh ticket', async () => {
    try {
      markGoogleRestart(window)
      expect(resumeGoogleRestart(window, '?error=SSO_FAILED')).toBe(true)
      renderAt(<SsoResult />, '/page?error=SSO_FAILED')
      expect(screen.getByRole('button', { name: 'Restart Google sign-in' })).toBeTruthy()
      cleanup()
      markGoogleRestart(window)
      const next = `?ticket=${MOCK_TICKETS.ssoLogin}&next=LOGIN`
      expect(resumeGoogleRestart(window, next)).toBe(true)
      renderAt(<SsoResult />, '/page' + next)
      expect(await screen.findByText('Home page')).toBeTruthy()
      expect(useAuthStore.getState().googleRestart).toBe(false)
    } finally {
      cleanup()
      useAuthStore.getState().setGoogleRestart(false)
    }
  })

  it('offers a clean visit to the existing account when the browser still has a session after restart', async () => {
    const calls = []
    server.use(http.post('*', ({ request }) => {
      calls.push(new URL(request.url).pathname)
      return HttpResponse.error()
    }))
    try {
      markGoogleRestart(window)
      const conflict = '?error=SSO_ACCOUNT_CONFLICT'
      expect(resumeGoogleRestart(window, conflict)).toBe(true)
      renderAt(<SsoResult />, '/page' + conflict)
      expect((await screen.findByRole('alert')).textContent).toContain('already be signed in')
      const current = screen.getByRole('link', { name: 'Open RoomScanner' })
      expect(current.getAttribute('href')).toBe('/')
      // A normal document navigation leaves this failed callback, even for a Google-only customer.
      const click = new MouseEvent('click', { bubbles: true, cancelable: true })
      let handled
      current.ownerDocument.addEventListener('click', (event) => {
        handled = event.defaultPrevented
        event.preventDefault()
      }, { once: true })
      fireEvent(current, click)
      expect(handled).toBe(false)
      expect(screen.getByRole('link', { name: 'Sign in' }).getAttribute('href')).toBe('/login')
      expect(calls).toEqual([])
    } finally {
      cleanup()
      useAuthStore.getState().setGoogleRestart(false)
    }
  })

  it('does not start an uncertain recovery when tab storage is blocked', () => {
    const blocked = { get sessionStorage() { throw new Error('unavailable') } }
    expect(markGoogleRestart(blocked)).toBe(false)
    expect(resumeGoogleRestart(blocked, '')).toBe(false)
  })

  it.each([
    ['lost response', 'LOGIN', () => HttpResponse.error()],
    ['unknown rotation', 'LOGIN', () => HttpResponse.json({ code: 'REFRESH_OUTCOME_UNKNOWN' }, { status: 503 })],
    ['unclassified failure', 'REGISTER', () => new HttpResponse(null, { status: 503 })],
  ])('requires a new Google sign-in after %s during restore', async (_, purpose, reply) => {
    let exchanges = 0
    let refreshes = 0
    server.use(
      http.post(API_BASE_URL + API_PATHS.auth.refresh, () => {
        refreshes += 1
        return reply()
      }),
      http.post(API_BASE_URL + API_PATHS.auth.ssoSession, () => {
        exchanges += 1
        return HttpResponse.json({ accessToken: 'unexpected', role: 'CUSTOMER' })
      }),
    )
    try {
      await restoreSession()
      renderAt(<SsoResult />, `/page?ticket=unused&next=${purpose}`)
      expect(await screen.findByText('Your previous session could not be confirmed. Start Google sign-in again.')).toBeTruthy()
      expect(screen.queryByRole('button', { name: 'Check session again' })).toBeNull()
      expect(screen.getByRole('button', { name: 'Restart Google sign-in' })).toBeTruthy()
      expect(screen.queryByLabelText('Birthday')).toBeNull()
      expect(refreshes).toBe(1)
      expect(exchanges).toBe(0)
    } finally {
      cleanup()
      useAuthStore.getState().setRestoring('done')
    }
  })

  it('recovers a failed session check without spending the Google ticket twice', async () => {
    let exchanges = 0
    server.use(
      http.get(API_BASE_URL + API_PATHS.auth.csrf, () => new HttpResponse(null, { status: 503 }), { once: true }),
      http.post(API_BASE_URL + API_PATHS.auth.refresh, () => new HttpResponse(null, { status: 401 })),
      http.post(API_BASE_URL + API_PATHS.auth.ssoSession, () => {
        exchanges += 1
        return HttpResponse.json({ accessToken: 'google', role: 'CUSTOMER' })
      }),
    )
    await restoreSession()
    try {
      renderAt(<SsoResult />, '/page?ticket=only-once&next=LOGIN')
      expect(exchanges).toBe(0)
      press('Check session again')
      expect(await screen.findByText('Home page')).toBeTruthy()
      expect(exchanges).toBe(1)
    } finally {
      cleanup()
      useAuthStore.getState().setRestoring('done')
    }
  })

  it('waits for Retry-After before offering another Google session check', async () => {
    server.use(http.post(API_BASE_URL + API_PATHS.auth.refresh, () =>
      HttpResponse.json({ code: 'AUTH_RATE_LIMITED' }, { status: 429, headers: { 'Retry-After': '20' } })))
    await restoreSession()
    try {
      renderAt(<GoogleButton />)
      expect(screen.getByRole('button', { name: /Check again in/ }).disabled).toBe(true)
    } finally {
      cleanup()
      useAuthStore.getState().setRestoring('done')
    }
  })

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

  it('offers an explicit retry when CSRF bootstrap failed before the POST', async () => {
    server.use(http.get(`${API_BASE_URL}${API_PATHS.auth.csrf}`, () => HttpResponse.error(), { once: true }))
    renderAt(<SsoResult />, `/page?ticket=${MOCK_TICKETS.ssoLogin}&next=LOGIN`)
    expect(await screen.findByText(/Could not prepare sign-in/)).toBeTruthy()
    expect(useAuthStore.getState().accessToken).toBeNull()
    press('Try again')
    expect(await screen.findByText('Home page')).toBeTruthy()
  })

  it('honours Retry-After and waits for a click even after the countdown', async () => {
    server.use(http.post(`${API_BASE_URL}${API_PATHS.auth.ssoSession}`, () =>
      HttpResponse.json({ code: 'AUTH_RATE_LIMITED' }, { status: 429, headers: { 'Retry-After': '1' } }),
    { once: true }))
    renderAt(<SsoResult />, `/page?ticket=${MOCK_TICKETS.ssoLogin}&next=LOGIN`)
    expect((await screen.findByRole('button', { name: 'Try again in 1s' })).disabled).toBe(true)
    const retry = await screen.findByRole('button', { name: 'Try again' }, { timeout: 3500 })
    expect(useAuthStore.getState().accessToken).toBeNull()
    fireEvent.click(retry)
    expect(await screen.findByText('Home page')).toBeTruthy()
  })

  it('requires a new flow after an ambiguous POST result', async () => {
    server.use(http.post(`${API_BASE_URL}${API_PATHS.auth.ssoSession}`, () => HttpResponse.error(), { once: true }))
    renderAt(<SsoResult />, `/page?ticket=${MOCK_TICKETS.ssoLogin}&next=LOGIN`)
    expect(await screen.findByText(/Start Google sign-in again/)).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Try again' })).toBeNull()
    expect(useAuthStore.getState().accessToken).toBeNull()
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
