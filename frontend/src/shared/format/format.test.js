import { describe, expect, it } from 'vitest'
import { formatDateRange, nightsBetween } from './formatDate'
import { formatMoney } from './formatMoney'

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

describe('formatDateRange', () => {
  it('writes a stay in one year as "Dec 4 – Dec 7, 2026"', () => {
    expect(formatDateRange('2026-12-04', '2026-12-07')).toBe('Dec 4 – Dec 7, 2026')
  })
  it('writes both years when the stay crosses new year', () => {
    expect(formatDateRange('2026-12-30', '2027-01-02')).toBe('Dec 30, 2026 – Jan 2, 2027')
  })
})

describe('nightsBetween', () => {
  it('counts nights between two stay dates', () => {
    expect(nightsBetween('2026-12-04', '2026-12-07')).toBe(3)
    expect(nightsBetween('2026-12-30', '2027-01-02')).toBe(3)
  })
  it('is 0 when a date is missing or the order is wrong', () => {
    expect(nightsBetween('', '2026-12-07')).toBe(0)
    expect(nightsBetween('2026-12-07', '2026-12-04')).toBe(0)
  })
})
