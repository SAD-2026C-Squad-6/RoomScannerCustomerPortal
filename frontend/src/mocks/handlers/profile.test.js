import { beforeEach, describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { avatarProblem, MOCK_AVATAR_URL, MOCK_CORRUPT_IMAGE_NAME, resetProfileMocks } from './profile'

// The profile mocks must answer like the API contract (§3) and the accepted addendum (PR #58).

describe('profile mocks', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetProfileMocks()
  })

  it('returns the signed-in customer profile', async () => {
    await expect(httpClient.get(API_PATHS.customers.me)).resolves.toMatchObject({
      email: 'liv.parker@example.com',
      phone: { callingCode: '+84', number: '912345678' },
      countryOfResidence: 'VN',
      birthday: '2001-04-06',
      passportNumberMasked: '•••••1234',
      avatarUrl: null,
    })
  })

  it('returns no passport for a customer who has none ("Not provided")', async () => {
    const headers = { Authorization: 'Bearer mock-access-token-no-passport' }
    await expect(httpClient.get(API_PATHS.customers.me, { headers })).resolves.toMatchObject({ passportNumberMasked: null })
  })

  it('never returns or stores the full passport number', async () => {
    const profile = await httpClient.get(API_PATHS.customers.me)
    expect(profile).not.toHaveProperty('passportNumber')
    await httpClient.put(API_PATHS.customers.me, { countryOfResidence: 'TW' })
    expect(JSON.stringify(sessionStorage)).not.toMatch(/passport|birthday|•/)
  })

  it('rejects a change to a read-only field', async () => {
    const result = httpClient.put(API_PATHS.customers.me, { birthday: '1990-01-01' })
    await expect(result).rejects.toMatchObject({
      status: 400,
      code: 'VALIDATION_FAILED',
      details: [{ field: 'birthday', issue: 'not_editable' }],
    })
  })

  it('saves only the fields sent, and keeps them for the next read', async () => {
    await expect(httpClient.put(API_PATHS.customers.me, { countryOfResidence: 'TW' })).resolves.toMatchObject({
      countryOfResidence: 'TW',
      phone: { number: '912345678' },
    })
    await expect(httpClient.get(API_PATHS.customers.me)).resolves.toMatchObject({ countryOfResidence: 'TW' })
  })

  it('rejects a phone number that is not digits', async () => {
    const result = httpClient.put(API_PATHS.customers.me, { phone: { callingCode: '+84', number: '91-234' } })
    await expect(result).rejects.toMatchObject({ status: 400, code: 'VALIDATION_FAILED' })
  })

  // The upload itself runs in the browser only: jsdom cannot read multipart bodies,
  // so the file checks are tested directly.
  describe('avatar file check', () => {
    const file = (type, size = 10, name = 'f') => new File([new Uint8Array(size)], name, { type })

    it('accepts a JPEG or PNG image', () => {
      expect(avatarProblem(file('image/png'))).toBeNull()
      expect(avatarProblem(file('image/jpeg', 5 * 1024 * 1024))).toBeNull()
      expect(MOCK_AVATAR_URL).toMatch(/^data:image\/svg/)
    })

    it.each([
      ['no file', undefined, 400],
      ['an empty file', file('image/png', 0), 400],
      ['a file that is not an image', file('text/plain'), 415],
      ['a WebP image (later, not in Sprint 3)', file('image/webp'), 415],
      ['an SVG image', file('image/svg+xml'), 415],
      ['an image over 5 MiB', file('image/jpeg', 5 * 1024 * 1024 + 1), 413],
      ['a broken image', file('image/png', 10, MOCK_CORRUPT_IMAGE_NAME), 422],
    ])('rejects %s', (_, input, status) => {
      expect(avatarProblem(input)).toMatchObject({ status })
    })
  })
})
