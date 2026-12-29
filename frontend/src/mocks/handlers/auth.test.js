import { beforeEach, describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { MOCK_ACCOUNTS, MOCK_TICKETS, MOCK_TOKENS, resetAuthMocks } from './auth'

// The account mocks must answer like the API contract (§1, §2), so pages built on them
// keep working when the real backend replaces them.

const login = (identifier, password = MOCK_ACCOUNTS.password, callingCode = null) =>
  httpClient.post(API_PATHS.auth.login, { identifier, callingCode, password })

const registration = (overrides = {}) => ({
  email: 'new.customer@example.com',
  phone: { callingCode: '+61', number: '412345678' },
  countryOfResidence: 'AU',
  birthday: '1992-06-14',
  passportNumber: null,
  password: 'Str0ng!pass',
  repeatPassword: 'Str0ng!pass',
  ...overrides,
})

describe('auth mocks', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetAuthMocks()
  })

  it('lists the countries of residence', async () => {
    const { countries } = await httpClient.get(API_PATHS.reference.countries)
    expect(countries).toContainEqual({ code: 'AU', name: 'Australia' })
    expect(countries).toContainEqual({ code: 'VN', name: 'Vietnam' })
  })

  describe('register', () => {
    it('creates an account waiting for activation', async () => {
      await expect(httpClient.post(API_PATHS.auth.register, registration())).resolves.toEqual({
        customerId: expect.any(String),
        status: 'PENDING_ACTIVATION',
      })
    })

    it('rejects a weak password and a repeat that does not match, field by field', async () => {
      const result = httpClient.post(API_PATHS.auth.register, registration({ password: 'weak', repeatPassword: 'other' }))
      await expect(result).rejects.toMatchObject({
        status: 400,
        code: 'VALIDATION_FAILED',
        details: [
          { field: 'password', issue: 'too_weak' },
          { field: 'repeatPassword', issue: 'not_equal' },
        ],
      })
    })

    it('rejects a phone number with 13 digits or more', async () => {
      const result = httpClient.post(API_PATHS.auth.register, registration({ phone: { callingCode: '+84', number: '1234567890123' } }))
      await expect(result).rejects.toMatchObject({ status: 400, details: [{ field: 'phone.number' }] })
    })

    it('rejects an email that is already registered', async () => {
      const result = httpClient.post(API_PATHS.auth.register, registration({ email: MOCK_ACCOUNTS.takenEmail }))
      await expect(result).rejects.toMatchObject({ status: 409, code: 'DUPLICATE_EMAIL' })
    })
  })

  it('activates with a valid link once, and rejects a bad or used one', async () => {
    const activate = (token) => httpClient.get(API_PATHS.auth.activate, { params: { token } })
    await expect(activate('mock-token-ok')).resolves.toMatchObject({ status: 'ACTIVE' })
    await expect(activate('mock-token-ok')).rejects.toMatchObject({ status: 400, code: 'ACTIVATION_TOKEN_INVALID' })
    await expect(activate(MOCK_TICKETS.activationInvalid)).rejects.toMatchObject({ status: 400, code: 'ACTIVATION_TOKEN_INVALID' })
  })

  describe('login', () => {
    it('signs in with email, or with phone + calling code', async () => {
      await expect(login(MOCK_ACCOUNTS.active)).resolves.toMatchObject({ tokenType: 'Bearer', expiresIn: 900, role: 'CUSTOMER' })
      const { number, callingCode } = MOCK_ACCOUNTS.activePhone
      await expect(login(number, MOCK_ACCOUNTS.password, callingCode)).resolves.toMatchObject({ role: 'CUSTOMER' })
    })

    it('needs a calling code for a phone login', async () => {
      await expect(login(MOCK_ACCOUNTS.activePhone.number)).rejects.toMatchObject({ status: 400, details: [{ field: 'phone', issue: 'invalid' }] })
    })

    it('gives the ADMIN role to the admin account', async () => {
      await expect(login(MOCK_ACCOUNTS.admin)).resolves.toMatchObject({ role: 'ADMIN' })
    })

    it.each([
      ['a wrong password', MOCK_ACCOUNTS.active, 'Wrong!pass1', 401, 'INVALID_CREDENTIALS'],
      ['an account not activated', MOCK_ACCOUNTS.pending, MOCK_ACCOUNTS.password, 403, 'ACCOUNT_NOT_ACTIVATED'],
      ['a not-activated account with a wrong password, without saying it is not activated', MOCK_ACCOUNTS.pending, 'Wrong!pass1', 401, 'INVALID_CREDENTIALS'],
      ['a locked account', MOCK_ACCOUNTS.locked, MOCK_ACCOUNTS.password, 423, 'ACCOUNT_LOCKED'],
    ])('rejects %s', async (_, identifier, password, status, code) => {
      await expect(login(identifier, password)).rejects.toMatchObject({ status, code })
    })

    it('sends the time left on a lock in Retry-After: 15 minutes, or less when the lock is ending', async () => {
      await expect(login(MOCK_ACCOUNTS.locked)).rejects.toMatchObject({ status: 423, retryAfterSeconds: 900 })
      await expect(login(MOCK_ACCOUNTS.lockEnding)).rejects.toMatchObject({ status: 423, retryAfterSeconds: 60 })
    })

    it('rejects too many attempts from one source with 429 and Retry-After, before looking at the account', async () => {
      await expect(login(MOCK_ACCOUNTS.rateLimited, 'any-password')).rejects.toMatchObject({
        status: 429,
        code: 'LOGIN_RATE_LIMITED',
        retryAfterSeconds: 30,
      })
    })
  })

  describe('Google sign-in', () => {
    const ssoSession = (ticket) => httpClient.post(API_PATHS.auth.ssoSession, { ticket })
    const ssoRegister = (ticket, number = '912345678') =>
      httpClient.post(API_PATHS.auth.ssoRegister, {
        ticket,
        phone: { callingCode: '+84', number },
        countryOfResidence: 'VN',
        birthday: '2001-04-06',
      })

    it('signs in an existing Google account', async () => {
      await expect(ssoSession(MOCK_TICKETS.ssoLogin)).resolves.toMatchObject({ role: 'CUSTOMER' })
    })

    it('rejects a ticket sent to the wrong endpoint with 401, and the right endpoint still takes it', async () => {
      await expect(ssoSession(MOCK_TICKETS.ssoNew)).rejects.toMatchObject({ status: 401, code: 'SSO_TICKET_INVALID' })
      await expect(ssoRegister(MOCK_TICKETS.ssoLogin)).rejects.toMatchObject({ status: 401, code: 'SSO_TICKET_INVALID' })
      await expect(ssoRegister(MOCK_TICKETS.ssoNew)).resolves.toMatchObject({ authMethod: 'SSO' })
    })

    it.each([
      ['no account any more', () => ssoSession(MOCK_TICKETS.ssoNotRegistered), 404, 'SSO_NOT_REGISTERED'],
      ['an account that cannot use Google', () => ssoSession(MOCK_TICKETS.ssoAccountUnavailable), 403, 'SSO_ACCOUNT_UNAVAILABLE'],
      ['Google sign-in down (session)', () => ssoSession(MOCK_TICKETS.ssoDown), 503, 'SSO_UNAVAILABLE'],
      ['an already registered Google account', () => ssoRegister(MOCK_TICKETS.ssoAlreadyRegistered), 409, 'SSO_ALREADY_REGISTERED'],
      ['an email taken meanwhile', () => ssoRegister(MOCK_TICKETS.ssoAccountConflict), 409, 'SSO_ACCOUNT_CONFLICT'],
      ['Google sign-in down (register)', () => ssoRegister(MOCK_TICKETS.ssoDown), 503, 'SSO_UNAVAILABLE'],
    ])('answers %s', async (_, call, status, code) => {
      await expect(call()).rejects.toMatchObject({ status, code })
    })

    it('tells a duplicate phone that can be corrected from one that needs a new Google sign-in', async () => {
      await expect(ssoRegister(MOCK_TICKETS.ssoNew, '999999999')).rejects.toMatchObject({
        status: 409,
        code: 'DUPLICATE_PHONE',
        details: [{ field: 'phone', issue: 'already_registered' }],
      })
      await expect(ssoRegister(MOCK_TICKETS.ssoNew, '888888888')).rejects.toMatchObject({
        status: 409,
        details: [{ field: 'phone', issue: 'restart_sso' }],
      })
    })

    it('registers a new Google account and signs it in', async () => {
      const body = { ticket: MOCK_TICKETS.ssoNew, phone: { callingCode: '+84', number: '912345678' }, countryOfResidence: 'VN', birthday: '2001-04-06' }
      await expect(httpClient.post(API_PATHS.auth.ssoRegister, body)).resolves.toMatchObject({
        status: 'ACTIVE',
        authMethod: 'SSO',
        accessToken: expect.any(String),
      })
    })

    it('rejects an unknown or used ticket', async () => {
      await expect(httpClient.post(API_PATHS.auth.ssoSession, { ticket: 'old' })).rejects.toMatchObject({ status: 401, code: 'SSO_TICKET_INVALID' })
    })
  })

  describe('sign-out recovery (#40 §7)', () => {
    const logout = (accessToken) =>
      httpClient.post(API_PATHS.auth.logout, null, { headers: { Authorization: `Bearer ${accessToken}` } })
    const refresh = () => httpClient.post(API_PATHS.auth.refresh) // no body: the session is in the cookie

    it('signs the recovery accounts in with the tokens that make sign-out fail', async () => {
      await expect(login(MOCK_ACCOUNTS.expiredSession)).resolves.toMatchObject({ accessToken: MOCK_TOKENS.expired })
      await expect(login(MOCK_ACCOUNTS.revokedSession)).resolves.toMatchObject({ accessToken: MOCK_TOKENS.expired })
      await expect(login(MOCK_ACCOUNTS.logoutDown)).resolves.toMatchObject({ accessToken: MOCK_TOKENS.logoutDown })
    })

    it('expired token: logout 401, one refresh, then logout 204 and the cookie is gone', async () => {
      await login(MOCK_ACCOUNTS.expiredSession)
      await expect(logout(MOCK_TOKENS.expired)).rejects.toMatchObject({ status: 401, code: 'ACCESS_TOKEN_EXPIRED' })
      const { accessToken } = await refresh()
      await expect(logout(accessToken)).resolves.toBeDefined()
      await expect(refresh()).rejects.toMatchObject({ status: 401 })
    })

    it('keeps the role of the signed-in account, and never puts the refresh token in the answer', async () => {
      expect(await login(MOCK_ACCOUNTS.admin)).not.toHaveProperty('refreshToken')
      const refreshed = await refresh()
      expect(refreshed.role).toBe('ADMIN')
      expect(refreshed).not.toHaveProperty('refreshToken')
    })

    it('rejected refresh token: the refresh answers 401 REFRESH_TOKEN_INVALID', async () => {
      await login(MOCK_ACCOUNTS.revokedSession)
      await expect(refresh()).rejects.toMatchObject({ status: 401, code: 'REFRESH_TOKEN_INVALID' })
    })

    it('auth service down: logout answers 503, so the customer is not signed out', async () => {
      await expect(logout(MOCK_TOKENS.logoutDown)).rejects.toMatchObject({ status: 503, code: 'AUTH_DEPENDENCY_UNAVAILABLE' })
    })
  })
})
