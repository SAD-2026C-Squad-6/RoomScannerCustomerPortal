import { describe, expect, it } from 'vitest'
import { defaultStayDates, formatDateRange, nightsBetween, stayDatesError } from './formatDate'
import { formatMoney } from './formatMoney'

describe('formatMoney', () => {
  it('formats USD cents, with the cents only when there are any', () => {
    expect(formatMoney({ amount: 12000, currency: 'USD' })).toBe('$120')
    expect(formatMoney({ amount: 8250, currency: 'USD' })).toBe('$82.50')
  })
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

describe('defaultStayDates', () => {
  it('is 3 nights from tomorrow, also across a new year', () => {
    expect(defaultStayDates(new Date(2026, 11, 13))).toEqual({ checkIn: '2026-12-14', checkOut: '2026-12-17' })
    expect(defaultStayDates(new Date(2026, 11, 30))).toEqual({ checkIn: '2026-12-31', checkOut: '2027-01-03' })
  })
})

describe('stayDatesError', () => {
  const today = '2026-12-13'
  const check = (checkIn, checkOut) => stayDatesError({ checkIn, checkOut }, { today, maxNights: 30 })
  it('accepts a stay from today up to the longest one allowed', () => {
    expect(check('2026-12-13', '2026-12-14')).toBeNull()
    expect(check('2026-12-13', '2027-01-12')).toBeNull() // 30 nights
  })
  it('explains what is wrong', () => {
    expect(check('', '2026-12-14')).toBe('Choose your check-in and check-out dates.')
    expect(check('2026-12-12', '2026-12-14')).toBe('Check-in cannot be in the past.')
    expect(check('2026-12-14', '2026-12-14')).toBe('Check-out must be after check-in.')
    expect(check('2026-12-13', '2027-01-13')).toBe('A stay can be at most 30 nights.')
  })
  it('has no length limit unless one is given', () => {
    expect(stayDatesError({ checkIn: '2026-12-13', checkOut: '2027-03-01' }, { today })).toBeNull()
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
