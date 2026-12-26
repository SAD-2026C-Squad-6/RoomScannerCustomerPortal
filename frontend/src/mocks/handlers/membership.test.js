import { beforeEach, describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { resetMembershipMocks, setMockPremiumCase } from './membership'

// The Premium mocks must answer like the API contract (5a).

const buy = (key) =>
  httpClient.post(API_PATHS.subscriptions.create, undefined, { headers: key ? { 'Idempotency-Key': key } : {} })
const mine = () => httpClient.get(API_PATHS.subscriptions.mine)

describe('membership mocks', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetMembershipMocks()
  })

  it('starts as STANDARD with no purchase', async () => {
    await expect(mine()).resolves.toMatchObject({ membershipTier: 'STANDARD', lastPurchase: null })
  })

  it('opens a checkout page that returns to the Premium result page', async () => {
    await expect(buy('key-1')).resolves.toMatchObject({ purchaseStatus: 'PENDING_PAYMENT', checkoutUrl: '/premium/result' })
  })

  it('is PENDING_PAYMENT for two reads, then PREMIUM for one year', async () => {
    await buy('key-1')
    expect((await mine()).lastPurchase.purchaseStatus).toBe('PENDING_PAYMENT')
    expect((await mine()).lastPurchase.purchaseStatus).toBe('PENDING_PAYMENT')
    const premium = await mine()
    expect(premium).toMatchObject({
      membershipTier: 'PREMIUM',
      pricePaid: { amount: 10000, currency: 'USD' },
      lastPurchase: { purchaseStatus: 'PAID' },
    })
    expect(Number(premium.activeTo.slice(0, 4)) - Number(premium.activeFrom.slice(0, 4))).toBe(1)
  })

  it('returns the same purchase for the same key, and 409 for a new key while it is pending', async () => {
    const first = await buy('key-1')
    await expect(buy('key-1')).resolves.toMatchObject({ subscriptionId: first.subscriptionId })
    await expect(buy('key-2')).rejects.toMatchObject({ status: 409, code: 'PAYMENT_IN_PROGRESS' })
  })

  it('failed: ends as FAILED with the exact cause, and a new key can try again', async () => {
    setMockPremiumCase('failed')
    await buy('key-1')
    await mine()
    await mine()
    await expect(mine()).resolves.toMatchObject({
      membershipTier: 'STANDARD',
      lastPurchase: { purchaseStatus: 'FAILED', failureReason: 'card_declined: insufficient_funds' },
    })
    await expect(buy('key-2')).resolves.toMatchObject({ purchaseStatus: 'PENDING_PAYMENT' })
  })

  it('slow: stays PENDING_PAYMENT', async () => {
    setMockPremiumCase('slow')
    await buy('key-1')
    await mine()
    await mine()
    expect((await mine()).lastPurchase.purchaseStatus).toBe('PENDING_PAYMENT')
    await expect(buy('key-2')).rejects.toMatchObject({ status: 409, code: 'PAYMENT_IN_PROGRESS' })
  })

  it('expired: STANDARD with an end date in the past, and Premium can be bought again', async () => {
    setMockPremiumCase('expired')
    const expired = await mine()
    expect(expired.membershipTier).toBe('STANDARD')
    expect(new Date(expired.activeTo).getTime()).toBeLessThan(Date.now())

    await buy('key-1')
    await mine()
    await mine()
    expect((await mine()).membershipTier).toBe('PREMIUM')
  })

  it('requires an Idempotency-Key', async () => {
    await expect(buy()).rejects.toMatchObject({ status: 400 })
  })
})
