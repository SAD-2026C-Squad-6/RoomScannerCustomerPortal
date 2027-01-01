import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { clearMockState, readMockState, writeMockState } from '../mockState'

// Mocks for sign-up, activation and login (card #44), from the API contract §1–§2:
// POST /auth/register, GET /auth/activate, GET /countries, POST /auth/login,
// GET /auth/csrf, POST /auth/refresh, POST /auth/logout, POST /auth/sso/session, POST /auth/sso/register.
//
// Login errors, the 15-minute lock, duplicate phone and the activation rules follow the
// account/profile addendum accepted on 13 Dec (docs/archive/api-contract/Account-Profile-Addendum-Proposed.md,
// PR #58). It is in the Internal contract, §1 and §2.
//
// The refresh token is an HttpOnly cookie (#40). A mock cannot set one, so the signed-in account is remembered in the
// mock state instead: like the cookie, it survives a reload and is never in a response body.

export const MOCK_ACCOUNTS = {
  password: 'Str0ng!pass', // the password of every mock account
  active: 'liv.parker@example.com', // also signs in with +84 912345678
  activePhone: { callingCode: '+84', number: '912345678' },
  pending: 'pending@example.com', // not activated yet → 403 with the right password
  locked: 'locked@example.com', // → 423 ACCOUNT_LOCKED, Retry-After 900 (just locked: 15 minutes)
  lockEnding: 'lock-ending@example.com', // → 423, Retry-After 60 (a lock that is almost over)
  rateLimited: 'rate-limited@example.com', // → 429 LOGIN_RATE_LIMITED, Retry-After 30 (too many attempts from one source);
  // register → 429 AUTH_RATE_LIMITED, Retry-After 30 (nothing created)
  // Sign-out recovery (#40 §7): these sign in normally, then logout / refresh fail as named.
  expiredSession: 'expired-session@example.com', // logout → 401 ACCESS_TOKEN_EXPIRED; refresh works, then logout → 204
  revokedSession: 'revoked-session@example.com', // logout → 401 ACCESS_TOKEN_EXPIRED; refresh → 401 REFRESH_TOKEN_INVALID
  logoutDown: 'logout-down@example.com', // logout → 503 AUTH_DEPENDENCY_UNAVAILABLE (not signed out)
  noPassport: 'no-passport@example.com', // profile without a passport → "Not provided"
  admin: 'admin@example.com', // role ADMIN
  takenEmail: 'taken@example.com', // register → 409 DUPLICATE_EMAIL
  takenPhone: '999999999', // register → 409 DUPLICATE_PHONE
}

export const MOCK_TICKETS = {
  activationInvalid: 'mock-token-invalid', // GET /auth/activate → 400 (unknown or expired)
  activationRateLimited: 'mock-token-rate-limited', // GET /auth/activate → 429 AUTH_RATE_LIMITED, Retry-After 30 (not used up)
  // any other token activates once; a second use → 400 (links work once)

  // Google tickets (#41 §5, Internal contract). Each one is for LOGIN or for REGISTER. Sent to the other
  // endpoint it is 401 SSO_TICKET_INVALID and is NOT used up, so the right endpoint still accepts it.
  ssoLogin: 'mock-sso-login', // LOGIN: session → 200
  ssoNew: 'mock-sso-new', // REGISTER: register → 201 (phone 999999999 → DUPLICATE_PHONE, 888888888 → restart_sso)
  ssoNotRegistered: 'mock-sso-not-registered', // LOGIN: 404 SSO_NOT_REGISTERED (account removed meanwhile; start again)
  ssoAccountUnavailable: 'mock-sso-unavailable-account', // LOGIN: 403 SSO_ACCOUNT_UNAVAILABLE
  ssoAlreadyRegistered: 'mock-sso-already-registered', // REGISTER: 409 SSO_ALREADY_REGISTERED (start again)
  ssoAccountConflict: 'mock-sso-conflict', // REGISTER: 409 SSO_ACCOUNT_CONFLICT (email taken meanwhile)
  ssoDown: 'mock-sso-down', // both: 503 SSO_UNAVAILABLE
}

const SSO_LOGIN_TICKETS = [MOCK_TICKETS.ssoLogin, MOCK_TICKETS.ssoNotRegistered, MOCK_TICKETS.ssoAccountUnavailable]
const SSO_REGISTER_TICKETS = [MOCK_TICKETS.ssoNew, MOCK_TICKETS.ssoAlreadyRegistered, MOCK_TICKETS.ssoAccountConflict]
const RESTART_SSO_PHONE = '888888888'

// Access tokens of the sign-out recovery accounts.
export const MOCK_TOKENS = {
  expired: 'mock-access-token-expired',
  logoutDown: 'mock-access-token-logout-down',
  noPassport: 'mock-access-token-no-passport',
}

const LOCK_SECONDS = 15 * 60 // 5 wrong passwords in 60 s lock the account for 15 minutes
const LOCK_ENDING_SECONDS = 60
const RATE_LIMIT_SECONDS = 30
const USED_TOKENS = 'auth.usedActivationTokens'
const COOKIE = 'auth.refreshCookie' // the account whose session the browser holds
const PASSWORD_RULE = /^(?=.*\d)(?=.*[A-Z])(?=.*[^A-Za-z0-9]).{8,}$/ // CP-REG-M01
const EMAIL_RULE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/ // CP-REG-M02
const PHONE_RULE = /^\d{1,12}$/ // CP-REG-M03: digits only, < 13 after the code

const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = [], headers) =>
  HttpResponse.json({ code, message, details }, { status, headers })
const ticketInvalid = () => error(401, 'SSO_TICKET_INVALID', 'Google sign-in has expired. Please try again.')

const session = (role = 'CUSTOMER', accessToken = 'mock-access-token') => ({
  accessToken,
  tokenType: 'Bearer',
  expiresIn: 900,
  role,
})

// The tokens each account signs in with (the recovery accounts get tokens that make logout / refresh fail).
function sessionFor(identifier) {
  if (identifier === MOCK_ACCOUNTS.admin) return session('ADMIN')
  if (identifier === MOCK_ACCOUNTS.expiredSession) return session('CUSTOMER', MOCK_TOKENS.expired)
  if (identifier === MOCK_ACCOUNTS.revokedSession) return session('CUSTOMER', MOCK_TOKENS.expired)
  if (identifier === MOCK_ACCOUNTS.logoutDown) return session('CUSTOMER', MOCK_TOKENS.logoutDown)
  if (identifier === MOCK_ACCOUNTS.noPassport) return session('CUSTOMER', MOCK_TOKENS.noPassport)
  return session()
}

function signIn(identifier) {
  writeMockState(COOKIE, identifier)
  return sessionFor(identifier)
}

const bearer = (request) => request.headers.get('Authorization')?.replace(/^Bearer /, '')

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

// The country codes of the backend's country table (V202612181500__reference_data.sql); the names come from the browser.
const COUNTRY_CODES = `
  AD AE AF AG AI AL AM AO AQ AR AS AT AU AW AX AZ BA BB BD BE BF BG BH BI BJ BL BM BN BO BQ BR BS BT BV BW BY
  BZ CA CC CD CF CG CH CI CK CL CM CN CO CR CU CV CW CX CY CZ DE DJ DK DM DO DZ EC EE EG EH ER ES ET FI FJ FK
  FM FO FR GA GB GD GE GF GG GH GI GL GM GN GP GQ GR GS GT GU GW GY HK HM HN HR HT HU ID IE IL IM IN IO IQ IR
  IS IT JE JM JO JP KE KG KH KI KM KN KP KR KW KY KZ LA LB LC LI LK LR LS LT LU LV LY MA MC MD ME MF MG MH MK
  ML MM MN MO MP MQ MR MS MT MU MV MW MX MY MZ NA NC NE NF NG NI NL NO NP NR NU NZ OM PA PE PF PG PH PK PL PM
  PN PR PS PT PW PY QA RE RO RS RU RW SA SB SC SD SE SG SH SI SJ SK SL SM SN SO SR SS ST SV SX SY SZ TC TD TF
  TG TH TJ TK TL TM TN TO TR TT TV TW TZ UA UG UM US UY UZ VA VC VE VG VI VN VU WF WS YE YT ZA ZM ZW
`
const countryName = new Intl.DisplayNames(['en'], { type: 'region', fallback: 'code' })
const MOCK_COUNTRIES = COUNTRY_CODES.trim()
  .split(/\s+/)
  .map((code) => ({ code, name: countryName.of(code) }))
  .sort((a, b) => a.name.localeCompare(b.name, 'en'))

export function resetAuthMocks() {
  clearMockState(USED_TOKENS)
  clearMockState(COOKIE)
}

export const authHandlers = [
  // GET /countries — the country-of-residence list (register and profile)
  // Like the backend: all 249 ISO 3166-1 countries (the reference data migration), sorted by name.
  http.get(url(API_PATHS.reference.countries), () => HttpResponse.json({ countries: MOCK_COUNTRIES })),

  // POST /auth/register → 201 { customerId, status: PENDING_ACTIVATION }
  http.post(url(API_PATHS.auth.register), async ({ request }) => {
    const body = await request.json()
    // The per-source limit (#82) runs first, before the account is looked up.
    if (body.email === MOCK_ACCOUNTS.rateLimited) {
      return error(429, 'AUTH_RATE_LIMITED', 'Too many attempts. Try again later.', [], {
        'Retry-After': String(RATE_LIMIT_SECONDS),
      })
    }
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

  // POST /auth/activation/resend → 202 for any well-formed email (the answer never says who has an account).
  // rate-limited@example.com → 429 AUTH_RATE_LIMITED, Retry-After 30; mail-down@example.com → 503 (nothing changed)
  http.post(url(API_PATHS.auth.activationResend), async ({ request }) => {
    const { email } = await request.json()
    if (email === MOCK_ACCOUNTS.rateLimited) {
      return error(429, 'AUTH_RATE_LIMITED', 'Too many attempts. Try again later.', [], {
        'Retry-After': String(RATE_LIMIT_SECONDS),
      })
    }
    if (!email || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) {
      return error(400, 'VALIDATION_FAILED', 'Some fields are not valid.', [{ field: 'email', issue: 'invalid' }])
    }
    if (email === 'mail-down@example.com') {
      return error(503, 'AUTH_DEPENDENCY_UNAVAILABLE', 'Sending emails is not available right now.')
    }
    return new HttpResponse(null, { status: 202 })
  }),

  // GET /auth/activate?token=… → 200 { customerId, status: ACTIVE }
  http.get(url(API_PATHS.auth.activate), ({ request }) => {
    const token = new URL(request.url).searchParams.get('token')
    if (token === MOCK_TICKETS.activationRateLimited) {
      return error(429, 'AUTH_RATE_LIMITED', 'Too many attempts. Try again later.', [], {
        'Retry-After': String(RATE_LIMIT_SECONDS),
      })
    }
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
    if (isPhone && (!callingCode || !/^[+][1-9]\d{0,2}$/.test(callingCode) || !PHONE_RULE.test(identifier))) {
      // Like the backend (AuthService.login): a phone it can't read is reported on `phone`.
      return error(400, 'VALIDATION_FAILED', 'Request is invalid.', [{ field: 'phone', issue: 'invalid' }])
    }
    // The lock is checked first; Retry-After is the time left, in seconds.
    if (identifier === MOCK_ACCOUNTS.locked || identifier === MOCK_ACCOUNTS.lockEnding) {
      const seconds = identifier === MOCK_ACCOUNTS.locked ? LOCK_SECONDS : LOCK_ENDING_SECONDS
      return error(423, 'ACCOUNT_LOCKED', 'Too many failed attempts. Try again later.', [], { 'Retry-After': String(seconds) })
    }

    const { activePhone } = MOCK_ACCOUNTS
    const known =
      [
        MOCK_ACCOUNTS.active,
        MOCK_ACCOUNTS.pending,
        MOCK_ACCOUNTS.admin,
        MOCK_ACCOUNTS.expiredSession,
        MOCK_ACCOUNTS.revokedSession,
        MOCK_ACCOUNTS.logoutDown,
        MOCK_ACCOUNTS.noPassport,
      ].includes(identifier) ||
      (identifier === activePhone.number && callingCode === activePhone.callingCode)
    if (!known || password !== MOCK_ACCOUNTS.password) {
      return error(401, 'INVALID_CREDENTIALS', 'Email/phone or password is incorrect.')
    }
    if (identifier === MOCK_ACCOUNTS.pending) {
      return error(403, 'ACCOUNT_NOT_ACTIVATED', 'Your account is not activated.') // only after the right password
    }
    return HttpResponse.json(signIn(identifier))
  }),

  // GET /auth/csrf → the names; the real one also sets the XSRF-TOKEN cookie (the mocks do not check the header)
  http.get(url(API_PATHS.auth.csrf), () => HttpResponse.json({ headerName: 'X-XSRF-TOKEN', cookieName: 'XSRF-TOKEN' })),

  // POST /auth/refresh — no body: the account comes from the cookie. No cookie, or a revoked one → 401
  http.post(url(API_PATHS.auth.refresh), () => {
    const account = readMockState(COOKIE, null)
    if (!account || account === MOCK_ACCOUNTS.revokedSession) {
      clearMockState(COOKIE)
      return error(401, 'REFRESH_TOKEN_INVALID', 'Your session has ended. Please sign in again.')
    }
    const { role, accessToken } = sessionFor(account)
    const keepsToken = accessToken === MOCK_TOKENS.logoutDown || accessToken === MOCK_TOKENS.noPassport
    return HttpResponse.json(session(role, keepsToken ? accessToken : 'mock-access-token-2'))
  }),

  // POST /auth/logout → 204; the recovery accounts' tokens make it fail (#40 §7)
  http.post(url(API_PATHS.auth.logout), ({ request }) => {
    const token = bearer(request)
    if (token === MOCK_TOKENS.expired) return error(401, 'ACCESS_TOKEN_EXPIRED', 'The access token has expired.')
    if (token === MOCK_TOKENS.logoutDown) {
      return error(503, 'AUTH_DEPENDENCY_UNAVAILABLE', 'Sign-out could not finish. Try again.')
    }
    clearMockState(COOKIE)
    return new HttpResponse(null, { status: 204 })
  }),

  // Google sign-in (design in card #41). The redirect to Google cannot be mocked;
  // open /auth/sso/result?ticket=mock-sso-login&next=LOGIN (or mock-sso-new&next=REGISTER) instead.

  // POST /auth/sso/session { ticket } → the same session as login
  http.post(url(API_PATHS.auth.ssoSession), async ({ request }) => {
    const { ticket } = await request.json()
    if (ticket === MOCK_TICKETS.ssoDown) return error(503, 'SSO_UNAVAILABLE', 'Google sign-in is not available right now.')
    // An unknown ticket, or a REGISTER ticket sent here: 401, and the ticket is not used up.
    if (!SSO_LOGIN_TICKETS.includes(ticket)) return ticketInvalid()
    if (ticket === MOCK_TICKETS.ssoNotRegistered) {
      return error(404, 'SSO_NOT_REGISTERED', 'There is no account for this Google account. Start Google sign-in again.')
    }
    if (ticket === MOCK_TICKETS.ssoAccountUnavailable) {
      return error(403, 'SSO_ACCOUNT_UNAVAILABLE', 'This account cannot sign in with Google.')
    }
    return HttpResponse.json(signIn(MOCK_ACCOUNTS.active))
  }),

  // POST /auth/sso/register { ticket, phone, countryOfResidence, birthday } → 201 account + session
  http.post(url(API_PATHS.auth.ssoRegister), async ({ request }) => {
    const body = await request.json()
    if (body.ticket === MOCK_TICKETS.ssoDown) return error(503, 'SSO_UNAVAILABLE', 'Google sign-in is not available right now.')
    // An unknown ticket, or a LOGIN ticket sent here: 401, and the ticket is not used up.
    if (!SSO_REGISTER_TICKETS.includes(body.ticket)) return ticketInvalid()
    // 400 comes before the ticket is used, so the customer can correct the form and send it again.
    const details = registerProblems(body, { sso: true })
    if (details.length) return error(400, 'VALIDATION_FAILED', 'Some fields are not valid.', details)
    if (body.ticket === MOCK_TICKETS.ssoAlreadyRegistered) {
      return error(409, 'SSO_ALREADY_REGISTERED', 'This Google account already has an account. Start Google sign-in again.')
    }
    if (body.ticket === MOCK_TICKETS.ssoAccountConflict) {
      return error(409, 'SSO_ACCOUNT_CONFLICT', 'This email is already used by another account.')
    }
    if (body.phone.number === MOCK_ACCOUNTS.takenPhone) {
      // Found before the ticket is used: correct the phone and send again with the same ticket.
      return error(409, 'DUPLICATE_PHONE', 'This phone number is already registered.', [{ field: 'phone', issue: 'already_registered' }])
    }
    if (body.phone.number === RESTART_SSO_PHONE) {
      // Found after the ticket was used (e.g. a race): only a new Google sign-in can continue.
      return error(409, 'DUPLICATE_PHONE', 'This phone number is already registered.', [{ field: 'phone', issue: 'restart_sso' }])
    }
    return HttpResponse.json(
      { customerId: 'mock-customer-sso', status: 'ACTIVE', authMethod: 'SSO', ...signIn(MOCK_ACCOUNTS.active) },
      { status: 201 },
    )
  }),
]
