import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { clearMockState, readMockState, writeMockState } from '../mockState'

// Mocks for sign-up, activation and login (card #44), from the API contract §1–§2:
// POST /auth/register, GET /auth/activate, GET /countries, POST /auth/login,
// POST /auth/refresh, POST /auth/logout, POST /auth/sso/session, POST /auth/sso/register.
//
// Login errors, the 15-minute lock, duplicate phone and the activation rules follow the
// account/profile addendum accepted on 13 Dec (docs/api-contract/Account-Profile-Addendum-Proposed.md,
// PR #58). It goes into the Internal contract with the #40 security plan.

export const MOCK_ACCOUNTS = {
  password: 'Str0ng!pass', // the password of every mock account
  active: 'liv.parker@example.com', // also signs in with +84 912345678
  activePhone: { callingCode: '+84', number: '912345678' },
  pending: 'pending@example.com', // not activated yet → 403 with the right password
  locked: 'locked@example.com', // → 423 ACCOUNT_LOCKED, Retry-After 900 (just locked: 15 minutes)
  lockEnding: 'lock-ending@example.com', // → 423, Retry-After 60 (a lock that is almost over)
  rateLimited: 'rate-limited@example.com', // → 429 LOGIN_RATE_LIMITED, Retry-After 30 (too many attempts from one source)
  admin: 'admin@example.com', // role ADMIN
  takenEmail: 'taken@example.com', // register → 409 DUPLICATE_EMAIL
  takenPhone: '999999999', // register → 409 DUPLICATE_PHONE
}

export const MOCK_TICKETS = {
  activationInvalid: 'mock-token-invalid', // GET /auth/activate → 400 (unknown or expired)
  // any other token activates once; a second use → 400 (links work once)
  ssoLogin: 'mock-sso-login', // POST /auth/sso/session → session
  ssoNew: 'mock-sso-new', // POST /auth/sso/session → 404 · POST /auth/sso/register → 201
}

const LOCK_SECONDS = 15 * 60 // 5 wrong passwords in 60 s lock the account for 15 minutes
const LOCK_ENDING_SECONDS = 60
const RATE_LIMIT_SECONDS = 30
const USED_TOKENS = 'auth.usedActivationTokens'
const PASSWORD_RULE = /^(?=.*\d)(?=.*[A-Z])(?=.*[^A-Za-z0-9]).{8,}$/ // CP-REG-M01
const EMAIL_RULE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/ // CP-REG-M02
const PHONE_RULE = /^\d{1,12}$/ // CP-REG-M03: digits only, < 13 after the code

const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = [], headers) =>
  HttpResponse.json({ code, message, details }, { status, headers })

const session = (role = 'CUSTOMER') => ({
  accessToken: 'mock-access-token',
  tokenType: 'Bearer',
  expiresIn: 900,
  refreshToken: 'mock-refresh-token',
  role,
})

function registerProblems(body, { sso = false } = {}) {
  const details = []
  if (!sso && !EMAIL_RULE.test(body.email ?? '')) details.push({ field: 'email', issue: 'invalid_format' })
  if (!body.phone?.callingCode) details.push({ field: 'phone.callingCode', issue: 'required' })
  if (!PHONE_RULE.test(body.phone?.number ?? '')) details.push({ field: 'phone.number', issue: 'invalid_format' })
  if (!body.countryOfResidence) details.push({ field: 'countryOfResidence', issue: 'required' })
  if (!body.birthday) details.push({ field: 'birthday', issue: 'required' })
  if (!sso && !PASSWORD_RULE.test(body.password ?? '')) details.push({ field: 'password', issue: 'too_weak' })
  if (!sso && body.password !== body.repeatPassword) details.push({ field: 'repeatPassword', issue: 'not_equal' })
  return details
}

export function resetAuthMocks() {
  clearMockState(USED_TOKENS)
}

export const authHandlers = [
  // GET /countries — the country-of-residence list (register and profile)
  http.get(url(API_PATHS.reference.countries), () =>
    HttpResponse.json({
      countries: [
        { code: 'AU', name: 'Australia' },
        { code: 'VN', name: 'Vietnam' },
        { code: 'TW', name: 'Taiwan' },
        { code: 'SG', name: 'Singapore' },
        { code: 'US', name: 'United States' },
      ],
    }),
  ),

  // POST /auth/register → 201 { customerId, status: PENDING_ACTIVATION }
  http.post(url(API_PATHS.auth.register), async ({ request }) => {
    const body = await request.json()
    const details = registerProblems(body)
    if (details.length) return error(400, 'VALIDATION_FAILED', 'Some fields are not valid.', details)
    if (body.email === MOCK_ACCOUNTS.takenEmail) {
      return error(409, 'DUPLICATE_EMAIL', 'This email is already registered.', [{ field: 'email', issue: 'already_registered' }])
    }
    if (body.phone.number === MOCK_ACCOUNTS.takenPhone) {
      return error(409, 'DUPLICATE_PHONE', 'This phone number is already registered.', [{ field: 'phone', issue: 'already_registered' }])
    }
    return HttpResponse.json({ customerId: 'mock-customer-new', status: 'PENDING_ACTIVATION' }, { status: 201 })
  }),

  // GET /auth/activate?token=… → 200 { customerId, status: ACTIVE }
  http.get(url(API_PATHS.auth.activate), ({ request }) => {
    const token = new URL(request.url).searchParams.get('token')
    const used = readMockState(USED_TOKENS, [])
    if (!token || token === MOCK_TICKETS.activationInvalid || used.includes(token)) {
      return error(400, 'ACTIVATION_TOKEN_INVALID', 'This activation link is invalid, expired, or already used.')
    }
    writeMockState(USED_TOKENS, [...used, token])
    return HttpResponse.json({ customerId: 'mock-customer-new', status: 'ACTIVE' })
  }),

  // POST /auth/login — email or phone + password
  http.post(url(API_PATHS.auth.login), async ({ request }) => {
    const { identifier, callingCode, password } = await request.json()
    // The per-source limit (#40, PR #49) runs before anything else, even before the account is looked up.
    if (identifier === MOCK_ACCOUNTS.rateLimited) {
      return error(429, 'LOGIN_RATE_LIMITED', 'Too many sign-in attempts. Try again later.', [], {
        'Retry-After': String(RATE_LIMIT_SECONDS),
      })
    }
    if (!identifier || !password) {
      return error(400, 'VALIDATION_FAILED', 'Email or phone and password are required.', [
        ...(identifier ? [] : [{ field: 'identifier', issue: 'required' }]),
        ...(password ? [] : [{ field: 'password', issue: 'required' }]),
      ])
    }
    const isPhone = /^\d+$/.test(identifier)
    if (isPhone && !callingCode) {
      return error(400, 'VALIDATION_FAILED', 'Phone login needs a country code.', [{ field: 'callingCode', issue: 'required' }])
    }
    // The lock is checked first; Retry-After is the time left, in seconds.
    if (identifier === MOCK_ACCOUNTS.locked || identifier === MOCK_ACCOUNTS.lockEnding) {
      const seconds = identifier === MOCK_ACCOUNTS.locked ? LOCK_SECONDS : LOCK_ENDING_SECONDS
      return error(423, 'ACCOUNT_LOCKED', 'Too many failed attempts. Try again later.', [], { 'Retry-After': String(seconds) })
    }

    const { activePhone } = MOCK_ACCOUNTS
    const known =
      [MOCK_ACCOUNTS.active, MOCK_ACCOUNTS.pending, MOCK_ACCOUNTS.admin].includes(identifier) ||
      (identifier === activePhone.number && callingCode === activePhone.callingCode)
    if (!known || password !== MOCK_ACCOUNTS.password) {
      return error(401, 'INVALID_CREDENTIALS', 'Email/phone or password is incorrect.')
    }
    if (identifier === MOCK_ACCOUNTS.pending) {
      return error(403, 'ACCOUNT_NOT_ACTIVATED', 'Your account is not activated.') // only after the right password
    }
    return HttpResponse.json(session(identifier === MOCK_ACCOUNTS.admin ? 'ADMIN' : 'CUSTOMER'))
  }),

  // POST /auth/refresh — rotates the token pair
  http.post(url(API_PATHS.auth.refresh), () =>
    HttpResponse.json({
      accessToken: 'mock-access-token-2',
      tokenType: 'Bearer',
      expiresIn: 900,
      refreshToken: 'mock-refresh-token-2',
      role: 'CUSTOMER',
    }),
  ),

  // POST /auth/logout → 204
  http.post(url(API_PATHS.auth.logout), () => new HttpResponse(null, { status: 204 })),

  // Google sign-in (design in card #41). The redirect to Google cannot be mocked;
  // open /auth/sso/result?ticket=mock-sso-login&next=LOGIN (or mock-sso-new&next=REGISTER) instead.

  // POST /auth/sso/session { ticket } → the same session as login
  http.post(url(API_PATHS.auth.ssoSession), async ({ request }) => {
    const { ticket } = await request.json()
    if (ticket === MOCK_TICKETS.ssoLogin) return HttpResponse.json(session())
    if (ticket === MOCK_TICKETS.ssoNew) return error(404, 'SSO_NOT_REGISTERED', 'No account for this Google account yet.')
    return error(401, 'SSO_TICKET_INVALID', 'Google sign-in has expired. Please try again.')
  }),

  // POST /auth/sso/register { ticket, phone, countryOfResidence, birthday } → 201 account + session
  http.post(url(API_PATHS.auth.ssoRegister), async ({ request }) => {
    const body = await request.json()
    if (body.ticket === MOCK_TICKETS.ssoLogin) {
      return error(409, 'SSO_ALREADY_REGISTERED', 'This Google account already has an account.')
    }
    if (body.ticket !== MOCK_TICKETS.ssoNew) {
      return error(401, 'SSO_TICKET_INVALID', 'Google sign-in has expired. Please try again.')
    }
    const details = registerProblems(body, { sso: true })
    if (details.length) return error(400, 'VALIDATION_FAILED', 'Some fields are not valid.', details)
    if (body.phone.number === MOCK_ACCOUNTS.takenPhone) {
      return error(409, 'DUPLICATE_PHONE', 'This phone number is already registered.', [{ field: 'phone', issue: 'already_registered' }])
    }
    return HttpResponse.json(
      { customerId: 'mock-customer-sso', status: 'ACTIVE', authMethod: 'SSO', ...session() },
      { status: 201 },
    )
  }),
]
