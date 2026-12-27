import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { clearMockState, readMockState, writeMockState } from '../mockState'

// Mocks for the profile page (card #44), from the API contract §3 and the account/profile
// addendum accepted on 13 Dec (docs/archive/api-contract/Account-Profile-Addendum-Proposed.md §6–§7, PR #58):
// GET /customers/me, PUT /customers/me, POST /customers/me/avatar.
// Saved changes (phone, country, avatar) are kept in sessionStorage, so a reload shows them.
// That is only for the mocks: the real pages keep the profile in memory (addendum §7).
// Birthday and the masked passport are read only and are never stored in the browser.
// Signed in as no-passport@example.com, the profile has no passport ("Not provided").

const STATE = 'profile'
const MAX_AVATAR_BYTES = 5 * 1024 * 1024 // 5 MiB
const AVATAR_TYPES = ['image/jpeg', 'image/png'] // Sprint 3: JPEG and PNG only (WebP later)
const EDITABLE = ['phone', 'countryOfResidence']
const PHONE_RULE = /^\d{1,12}$/
const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = []) => HttpResponse.json({ code, message, details }, { status })

// A grey circle, so the page shows a picture without a real image server.
// Only a placeholder: SVG uploads are not allowed.
export const MOCK_AVATAR_URL =
  'data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" width="96" height="96"><circle cx="48" cy="48" r="48" fill="%23c4c9d4"/></svg>'

// A file with this name is a "broken image" → 422 INVALID_IMAGE.
export const MOCK_CORRUPT_IMAGE_NAME = 'corrupt.png'

// Read-only fields: the backend returns them, the customer cannot change them.
const READ_ONLY = {
  birthday: '2001-04-06',
  passportNumberMasked: '•••••1234', // never the full number
}

const initialProfile = () => ({
  customerId: '457dc4b2-c157-57ca-8516-15ec868bbb99',
  email: 'liv.parker@example.com',
  phone: { callingCode: '+84', number: '912345678' },
  countryOfResidence: 'VN',
  avatarUrl: null,
})

export function resetProfileMocks() {
  clearMockState(STATE)
}

const readProfile = () => readMockState(STATE, initialProfile())
const NO_PASSPORT_TOKEN = 'mock-access-token-no-passport' // MOCK_TOKENS.noPassport in auth.js
const withReadOnly = (profile, request) => ({
  ...profile,
  ...READ_ONLY,
  ...(request?.headers.get('Authorization') === `Bearer ${NO_PASSPORT_TOKEN}` ? { passportNumberMasked: null } : {}),
})

// Checks the uploaded file; returns null when it can be saved.
// Kept apart from the handler so tests can check it: jsdom cannot read multipart bodies.
export function avatarProblem(file) {
  if (!file || typeof file === 'string' || file.size === 0) {
    return { status: 400, code: 'VALIDATION_FAILED', message: 'Choose an image.', detail: { field: 'file', issue: 'required' } }
  }
  if (file.size > MAX_AVATAR_BYTES) {
    return { status: 413, code: 'FILE_TOO_LARGE', message: 'The image must be 5 MiB or smaller.', detail: { field: 'file', issue: 'too_large' } }
  }
  if (!AVATAR_TYPES.includes(file.type)) {
    return { status: 415, code: 'UNSUPPORTED_FILE_TYPE', message: 'Use a JPEG or PNG image.', detail: { field: 'file', issue: 'unsupported_type' } }
  }
  if (file.name === MOCK_CORRUPT_IMAGE_NAME) {
    return { status: 422, code: 'INVALID_IMAGE', message: 'This image cannot be read.', detail: { field: 'file', issue: 'invalid_image' } }
  }
  return null
}

export const profileHandlers = [
  // GET /customers/me
  http.get(url(API_PATHS.customers.me), ({ request }) => HttpResponse.json(withReadOnly(readProfile(), request))),

  // PUT /customers/me — only phone and countryOfResidence can change
  http.put(url(API_PATHS.customers.me), async ({ request }) => {
    const body = await request.json()
    const details = Object.keys(body)
      .filter((field) => !EDITABLE.includes(field))
      .map((field) => ({ field, issue: 'not_editable' }))
    if (body.phone && (!body.phone.callingCode || !PHONE_RULE.test(body.phone.number ?? ''))) {
      details.push({ field: 'phone.number', issue: 'invalid_format' })
    }
    if ('countryOfResidence' in body && !body.countryOfResidence) {
      details.push({ field: 'countryOfResidence', issue: 'required' })
    }
    if (details.length) return error(400, 'VALIDATION_FAILED', 'Some fields are not valid.', details)

    const saved = { ...readProfile() }
    if (body.phone) saved.phone = body.phone
    if (body.countryOfResidence) saved.countryOfResidence = body.countryOfResidence
    writeMockState(STATE, saved)
    return HttpResponse.json(withReadOnly(saved, request))
  }),

  // POST /customers/me/avatar — multipart/form-data, field "file"
  http.post(url(API_PATHS.customers.avatar), async ({ request }) => {
    const form = await request.formData()
    const problem = avatarProblem(form.get('file'))
    if (problem) return error(problem.status, problem.code, problem.message, [problem.detail])
    const saved = { ...readProfile(), avatarUrl: MOCK_AVATAR_URL }
    writeMockState(STATE, saved)
    return HttpResponse.json({ avatarUrl: saved.avatarUrl })
  }),
]
