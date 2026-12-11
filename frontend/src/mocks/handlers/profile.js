import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { clearMockState, readMockState, writeMockState } from '../mockState'

// Mocks for the profile page (card #44), from the API contract §3:
// GET /customers/me, PUT /customers/me, POST /customers/me/avatar.
// Saved changes are kept in sessionStorage, so a reload shows them.

const STATE = 'profile'
const MAX_AVATAR_BYTES = 5 * 1024 * 1024 // proposed limit (open question 4)
const PHONE_RULE = /^\d{1,12}$/
const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = []) => HttpResponse.json({ code, message, details }, { status })

// A grey circle, so the page shows a picture without a real image server.
export const MOCK_AVATAR_URL =
  'data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" width="96" height="96"><circle cx="48" cy="48" r="48" fill="%23c4c9d4"/></svg>'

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

// Checks the uploaded file; returns null when it can be saved.
// Kept apart from the handler so tests can check it: jsdom cannot read multipart bodies.
export function avatarProblem(file) {
  if (!file || typeof file === 'string') {
    return { status: 400, code: 'VALIDATION_FAILED', message: 'Choose an image.', detail: { field: 'file', issue: 'required' } }
  }
  if (!file.type.startsWith('image/')) {
    // proposed code (open question 4)
    return { status: 415, code: 'UNSUPPORTED_FILE_TYPE', message: 'The file must be an image.', detail: { field: 'file', issue: 'not_image' } }
  }
  if (file.size > MAX_AVATAR_BYTES) {
    // proposed code (open question 4)
    return { status: 413, code: 'FILE_TOO_LARGE', message: 'The image must be 5 MB or smaller.', detail: { field: 'file', issue: 'too_large' } }
  }
  return null
}

export const profileHandlers = [
  // GET /customers/me
  http.get(url(API_PATHS.customers.me), () => HttpResponse.json(readProfile())),

  // PUT /customers/me — only phone and countryOfResidence can change
  http.put(url(API_PATHS.customers.me), async ({ request }) => {
    const body = await request.json()
    const details = []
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
    return HttpResponse.json(saved)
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
