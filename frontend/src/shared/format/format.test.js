import { describe, expect, it } from 'vitest'
import {
  defaultStayDates,
  eventStayDates,
  formatDateRange,
  formatEventDates,
  formatEventStart,
  formatTimeAgo,
  nightsBetween,
  stayDatesError,
} from './formatDate'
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

describe('formatEventDates', () => {
  const VIETNAM = 'Asia/Ho_Chi_Minh'
  it('uses the day in the city, and an event that ends at 00:00 ends on the day before', () => {
    expect(formatEventDates('2027-04-11T17:00:00Z', '2027-04-14T17:00:00Z', VIETNAM)).toBe('Apr 12 – Apr 14, 2027')
  })
  it('starts on the next day in Sydney when it is still evening in UTC', () => {
    expect(formatEventDates('2026-12-03T20:00:00Z', '2026-12-06T08:00:00Z', 'Australia/Sydney')).toBe('Dec 4 – Dec 6, 2026')
  })
  it('writes a one-day event as one date', () => {
    expect(formatEventDates('2027-09-15T01:00:00Z', '2027-09-15T14:00:00Z', VIETNAM)).toBe('Sep 15, 2027')
  })
  it('writes both years when the event crosses new year', () => {
    expect(formatEventDates('2026-12-30T01:00:00Z', '2027-01-02T10:00:00Z', VIETNAM)).toBe('Dec 30, 2026 – Jan 2, 2027')
  })
})

describe('formatEventStart', () => {
  const STARTS_AT = '2026-12-03T20:00:00Z' // already Dec 4 in Sydney
  it('is the day in the city of the event', () => {
    expect(formatEventStart(STARTS_AT, 'Australia/Sydney')).toBe('Dec 4, 2026')
  })
  it('is the moment in UTC, and says so, when the time zone is not known', () => {
    expect(formatEventStart(STARTS_AT, undefined).replace(/\s/g, ' ')).toBe('Dec 3, 2026, 8:00 PM UTC')
  })
})

describe('formatTimeAgo', () => {
  const now = new Date(2026, 11, 26, 12, 0)
  const HOUR = 60
  const DAY = 24 * HOUR
  it.each([
    [-1, 'Just now'], // the clock of this computer is a little behind
    [0, 'Just now'],
    [1, '1 min ago'],
    [59, '59 mins ago'],
    [HOUR, '1 hour ago'],
    [DAY - 1, '23 hours ago'],
    [DAY, 'Yesterday'],
    [2 * DAY - 1, 'Yesterday'],
    [2 * DAY, '2 days ago'],
    [7 * DAY - 1, '6 days ago'],
    [7 * DAY, 'Dec 19, 2026'],
  ])('%i minutes ago is "%s"', (minutes, text) => {
    expect(formatTimeAgo(new Date(now - minutes * 60_000).toISOString(), now)).toBe(text)
  })
})

describe('defaultStayDates', () => {
  it('is 3 nights from tomorrow, also across a new year', () => {
    expect(defaultStayDates(new Date(2026, 11, 13))).toEqual({ checkIn: '2026-12-14', checkOut: '2026-12-17' })
    expect(defaultStayDates(new Date(2026, 11, 30))).toEqual({ checkIn: '2026-12-31', checkOut: '2027-01-03' })
  })
})

describe('eventStayDates', () => {
  // Dec 4 – Dec 6 in Sydney
  const JAZZ = { startsAt: '2026-12-03T20:00:00Z', endsAt: '2026-12-06T08:00:00Z', timeZone: 'Australia/Sydney' }
  it('is from the first day to the day after the last day, in the city', () => {
    expect(eventStayDates(JAZZ, '2026-11-01')).toEqual({ checkIn: '2026-12-04', checkOut: '2026-12-07' })
  })
  it('starts today when the event is already on, and is null when it is over', () => {
    expect(eventStayDates(JAZZ, '2026-12-06')).toEqual({ checkIn: '2026-12-06', checkOut: '2026-12-07' })
    expect(eventStayDates(JAZZ, '2026-12-07')).toBeNull()
  })
  it('is at most 30 nights', () => {
    expect(eventStayDates({ ...JAZZ, endsAt: '2027-02-28T08:00:00Z' }, '2026-11-01')).toEqual({
      checkIn: '2026-12-04',
      checkOut: '2027-01-03',
    })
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
