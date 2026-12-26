import { describe, expect, it } from 'vitest'
import { cityLabel, toSupportedCities } from './cityLabels'
import { initialsOf, lowestPricePerNight, providerTypeLabel } from './providerSummary'

describe('providerSummary', () => {
  it('picks the cheapest room summary', () => {
    const provider = {
      roomSummaries: [
        { pricePerNight: { amount: 18900, currency: 'USD' } },
        { pricePerNight: { amount: 12000, currency: 'USD' } },
      ],
    }
    expect(lowestPricePerNight(provider)).toEqual({ amount: 12000, currency: 'USD' })
  })
  it('returns null when there are no room summaries', () => {
    expect(lowestPricePerNight({ roomSummaries: [] })).toBeNull()
    expect(lowestPricePerNight({})).toBeNull()
  })
  it('labels the provider type codes and keeps an unknown one', () => {
    expect(providerTypeLabel('MOTEL_HOSTEL')).toBe('Motel/Hostel')
    expect(providerTypeLabel('CAPSULE')).toBe('CAPSULE')
  })
  it('builds initials', () => {
    expect(initialsOf('Harborview Hostel')).toBe('HH')
    expect(initialsOf('')).toBe('')
  })
})

describe('cityLabels', () => {
  const hcm = { cityId: 'VN-HCM', name: 'Ho Chi Minh City', countryCode: 'VN' }
  const syd = { cityId: 'AU-SYD', name: 'Sydney', countryCode: 'AU' }
  it('labels a city with its country', () => {
    expect(cityLabel(hcm)).toBe('Ho Chi Minh City, Vietnam')
    expect(cityLabel(undefined)).toBe('')
  })
  it('keeps Vietnam and Australia only, Vietnam first', () => {
    const paris = { cityId: 'FR-PAR', name: 'Paris', countryCode: 'FR' }
    expect(toSupportedCities([syd, paris, hcm]).map((c) => c.cityId)).toEqual(['VN-HCM', 'AU-SYD'])
  })
})
