import { describe, expect, it } from 'vitest'
import { cityTimeToUtc, utcToCityTime } from './zonedTime'

describe('city time ↔ UTC', () => {
  it('reads the typed time in the event city, as in the contract example', () => {
    expect(cityTimeToUtc('2027-04-12T00:00', 'Asia/Ho_Chi_Minh')).toBe('2027-04-11T17:00:00Z')
    expect(utcToCityTime('2027-04-11T17:00:00Z', 'Asia/Ho_Chi_Minh')).toBe('2027-04-12T00:00')
  })

  it('follows summer time in Sydney', () => {
    expect(cityTimeToUtc('2027-01-10T20:00', 'Australia/Sydney')).toBe('2027-01-10T09:00:00Z') // UTC+11
    expect(cityTimeToUtc('2027-07-10T20:00', 'Australia/Sydney')).toBe('2027-07-10T10:00:00Z') // UTC+10
    expect(utcToCityTime('2027-07-10T10:00:00Z', 'Australia/Sydney')).toBe('2027-07-10T20:00')
  })

  it('gives nothing for an empty field', () => {
    expect(cityTimeToUtc('', 'Australia/Sydney')).toBeNull()
    expect(utcToCityTime(null, 'Australia/Sydney')).toBe('')
  })
})
