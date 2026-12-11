import { beforeEach, describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { avatarProblem, MOCK_AVATAR_URL, resetProfileMocks } from './profile'

// The profile mocks must answer like the API contract (§3).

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
      avatarUrl: null,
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
    const file = (type, size = 10) => new File([new Uint8Array(size)], 'f', { type })

    it('accepts an image', () => {
      expect(avatarProblem(file('image/png'))).toBeNull()
      expect(MOCK_AVATAR_URL).toMatch(/^data:image\/svg/)
    })

    it.each([
      ['no file', undefined, 400],
      ['a file that is not an image', file('text/plain'), 415],
      ['an image over 5 MB', file('image/jpeg', 5 * 1024 * 1024 + 1), 413],
    ])('rejects %s', (_, input, status) => {
      expect(avatarProblem(input)).toMatchObject({ status })
    })
  })
})
