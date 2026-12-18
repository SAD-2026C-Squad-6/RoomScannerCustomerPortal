import { describe, expect, it } from 'vitest'
import { toSearchParams } from './searchService'

describe('toSearchParams', () => {
  const stay = { checkIn: '2027-01-15', checkOut: '2027-01-18' }

  it('sends only the city, the dates and the page size when nothing else is filled', () => {
    expect(
      toSearchParams({ cityId: 'VN-HCM', keyword: '  ', ...stay, providerTypes: [], roomTypes: [], amenities: [] }),
    ).toEqual({ cityId: 'VN-HCM', ...stay, pageSize: 20 })
  })
  it('sends keyword, lists as comma separated values and the cursor', () => {
    expect(
      toSearchParams(
        {
          cityId: 'AU-SYD',
          keyword: ' he ',
          ...stay,
          providerTypes: ['HOTEL', 'HOMESTAY'],
          roomTypes: ['BUNK', 'DOUBLE'],
          amenities: ['FREE_WIFI', 'KITCHEN'],
        },
        'abc',
      ),
    ).toEqual({
      cityId: 'AU-SYD',
      keyword: 'he',
      ...stay,
      providerTypes: 'HOTEL,HOMESTAY',
      roomTypes: 'BUNK,DOUBLE',
      amenities: 'FREE_WIFI,KITCHEN',
      cursor: 'abc',
      pageSize: 20,
    })
  })
})
