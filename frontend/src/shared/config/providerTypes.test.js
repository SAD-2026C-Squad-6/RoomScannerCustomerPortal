import { describe, expect, it } from 'vitest'
import { providerTypeLabel } from './providerTypes'

describe('providerTypes', () => {
  it('labels the provider type codes and keeps an unknown one', () => {
    expect(providerTypeLabel('MOTEL_HOSTEL')).toBe('Motel/Hostel')
    expect(providerTypeLabel('CAPSULE')).toBe('CAPSULE')
  })
})
