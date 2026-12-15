import { beforeEach, describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { MOCK_ACCOUNTS, MOCK_TICKETS, resetAuthMocks } from './auth'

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
      await expect(login(MOCK_ACCOUNTS.activePhone.number)).rejects.toMatchObject({ status: 400, details: [{ field: 'callingCode' }] })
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
    it('signs in an existing Google account and sends a new one to register', async () => {
      await expect(httpClient.post(API_PATHS.auth.ssoSession, { ticket: MOCK_TICKETS.ssoLogin })).resolves.toMatchObject({ role: 'CUSTOMER' })
      await expect(httpClient.post(API_PATHS.auth.ssoSession, { ticket: MOCK_TICKETS.ssoNew })).rejects.toMatchObject({
        status: 404,
        code: 'SSO_NOT_REGISTERED',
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
})
