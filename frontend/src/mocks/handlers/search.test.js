import { describe, expect, it } from 'vitest'
import { AMENITY_OPTIONS } from '../../modules/search/constants/searchOptions'
import { searchService } from '../../modules/search/services/searchService'
import { TIMEOUT_KEYWORD } from './searchRules'

// Checks the GET /search mock against the External contract §4.

const search = (criteria, options) =>
  searchService.searchProviders({ cityId: 'VN-HCM', checkIn: '2099-01-15', checkOut: '2099-01-18', ...criteria }, options)

describe('GET /search mock', () => {
  it('answers with the fields of the contract and nothing else', async () => {
    const { providers } = await search()
    expect(Object.keys(providers[0]).sort()).toEqual(
      ['amenities', 'logoUrl', 'name', 'overallRating', 'providerId', 'roomSummaries', 'roomTypes', 'type'],
    )
    expect(Object.keys(providers[0].roomSummaries[0]).sort()).toEqual(['pricePerNight', 'quantityAvailable', 'roomId', 'roomType'])
  })

  it('pages by 20 without repeating or skipping a provider', async () => {
    const first = await search()
    const second = await search({}, { cursor: first.nextCursor })
    const all = [...first.providers, ...second.providers]
    expect([first.providers.length, second.providers.length, second.nextCursor]).toEqual([20, 4, null])
    expect(new Set(all.map((p) => p.providerId)).size).toBe(24)
  })

  it('narrows by provider type, and combines room types and amenities with OR', async () => {
    const { providers } = await search({ providerTypes: ['HOMESTAY'], roomTypes: ['BUNK'], amenities: ['KITCHEN'] })
    expect(providers.length).toBeGreaterThan(0)
    expect(providers.every((p) => p.type === 'HOMESTAY')).toBe(true)
    expect(providers.every((p) => p.roomTypes.includes('BUNK') || p.amenities.includes('KITCHEN'))).toBe(true)
    expect(providers.some((p) => !p.roomTypes.includes('BUNK'))).toBe(true) // OR, not AND
  })

  it.each(AMENITY_OPTIONS)('finds "$label", ticked or typed', async ({ value, label }) => {
    const { providers } = await search({ amenities: [value] })
    expect(providers.length).toBeGreaterThan(0)
    expect(providers.every((p) => p.amenities.includes(value))).toBe(true)
    expect((await search({ keyword: label })).providers).toEqual(providers)
  })

  // The two examples of the SRS: CP-SEARCH-S01 and CP-SEARCH-M01.
  it('finds part of a name in any case: "he"', async () => {
    const names = (await search({ keyword: 'HE' })).providers.map((p) => p.name)
    expect(names).toEqual(expect.arrayContaining(['Sheraton Hotel', 'Henry Suites']))
    expect(names.every((name) => name.toLowerCase().includes('he'))).toBe(true)
  })

  it('understands "Single Bed Free WiFi Homestay"', async () => {
    const { providers } = await search({ keyword: 'Single Bed Free WiFi Homestay' })
    expect(providers.length).toBeGreaterThan(0)
    expect(providers.every((p) => p.type === 'HOMESTAY')).toBe(true)
    expect(providers.every((p) => p.roomTypes.includes('SINGLE_TWIN') || p.amenities.includes('FREE_WIFI'))).toBe(true)
  })

  it('returns only the rooms that match, so the price on the card is of a matching room', async () => {
    const maiHouse = async (criteria) => (await search(criteria)).providers.find((p) => p.name === 'Mai House')
    expect((await maiHouse()).roomSummaries.map((room) => room.roomType)).toEqual(['SINGLE_TWIN', 'DOUBLE'])
    expect((await maiHouse({ amenities: ['KITCHEN'] })).roomSummaries.map((room) => room.roomType)).toEqual(['DOUBLE'])
  })

  it('answers 504 PARTNER_TIMEOUT for the timeout keyword and 400 for wrong dates', async () => {
    await expect(search({ keyword: TIMEOUT_KEYWORD })).rejects.toMatchObject({ status: 504, code: 'PARTNER_TIMEOUT' })
    await expect(search({ checkOut: '2099-01-15' })).rejects.toMatchObject({ status: 400, code: 'VALIDATION_FAILED' })
  })
})
