import { afterEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../../shared/http/httpClient', () => ({
  httpClient: { get: vi.fn(() => Promise.resolve({ providers: [] })) },
}))

const { httpClient } = await import('../../../shared/http/httpClient')
const { homeService, STAYS_MAX_AGE_MS } = await import('./homeService')

const stay = { cityId: 'AU-SYD', checkIn: '2099-01-15', checkOut: '2099-01-18' }

describe('homeService.searchStays', () => {
  afterEach(() => vi.restoreAllMocks())

  it('shares one search for a few minutes, then asks again so prices stay fresh', async () => {
    const now = vi.spyOn(Date, 'now').mockReturnValue(1_000_000)
    await homeService.searchStays(stay)
    await homeService.searchStays(stay) // the hero and the featured section
    expect(httpClient.get).toHaveBeenCalledTimes(1)

    now.mockReturnValue(1_000_000 + STAYS_MAX_AGE_MS + 1)
    await homeService.searchStays(stay)
    expect(httpClient.get).toHaveBeenCalledTimes(2)
  })
})
