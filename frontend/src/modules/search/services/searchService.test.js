import { describe, expect, it } from 'vitest'
import { toSearchParams } from './searchService'

describe('toSearchParams', () => {
  it('sends only the city when nothing else is filled', () => {
    expect(toSearchParams({ cityId: 'VN-HCM', term: '  ', roomTypes: [], services: [] })).toEqual({ cityId: 'VN-HCM' })
  })
  it('sends keyword, lists as comma separated values and the cursor', () => {
    expect(
      toSearchParams(
        { cityId: 'AU-SYD', term: ' he ', roomTypes: ['BUNK', 'DOUBLE'], services: ['FREE_WIFI', 'KITCHEN'] },
        'abc',
      ),
    ).toEqual({ cityId: 'AU-SYD', term: 'he', roomType: 'BUNK,DOUBLE', services: 'FREE_WIFI,KITCHEN', cursor: 'abc' })
  })
})
