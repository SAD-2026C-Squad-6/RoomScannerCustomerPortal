import { describe, expect, it } from 'vitest'
import { cityLabel, toSupportedCities } from './cityLabels'
import { formatMoney } from './formatMoney'
import { initialsOf, lowestPricePerNight } from './providerSummary'

describe('formatMoney', () => {
  it('formats AUD minor units (cents)', () => {
    expect(formatMoney({ amount: 12000, currency: 'AUD' })).toBe('A$120')
    expect(formatMoney({ amount: 12050, currency: 'AUD' })).toBe('A$120.50')
  })
  it('formats VND as whole đồng, symbol after the number', () => {
    expect(formatMoney({ amount: 1800000, currency: 'VND' })).toBe('1,800,000 ₫')
  })
  it('returns an empty string for missing money', () => {
    expect(formatMoney(null)).toBe('')
  })
})

describe('providerSummary', () => {
  it('picks the cheapest room summary', () => {
    const provider = {
      roomSummaries: [
        { pricePerNight: { amount: 18900, currency: 'AUD' } },
        { pricePerNight: { amount: 12000, currency: 'AUD' } },
      ],
    }
    expect(lowestPricePerNight(provider)).toEqual({ amount: 12000, currency: 'AUD' })
  })
  it('returns null when there are no room summaries', () => {
    expect(lowestPricePerNight({ roomSummaries: [] })).toBeNull()
    expect(lowestPricePerNight({})).toBeNull()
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
