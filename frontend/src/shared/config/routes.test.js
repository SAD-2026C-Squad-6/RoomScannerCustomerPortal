import { describe, expect, it } from 'vitest'
import { toEvent, toPaymentResult, toProvider, toRoom } from './routes'

describe('link builders', () => {
  it('fill the route patterns and encode the ids', () => {
    expect(toProvider('p-1')).toBe('/providers/p-1')
    expect(toRoom('p-1', 'r 7')).toBe('/providers/p-1/rooms/r%207')
    expect(toEvent('e-3')).toBe('/events/e-3')
    expect(toPaymentResult('o-9')).toBe('/payment/result?orderId=o-9')
  })
})
