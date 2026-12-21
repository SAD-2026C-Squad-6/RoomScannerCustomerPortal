import { beforeEach, describe, expect, it } from 'vitest'
import { useAuthStore } from '../../../shared/state/authStore'
import { usePremiumPurchaseStore } from '../../../shared/state/premiumPurchaseStore'
import { paymentAttempt } from './paymentAttempt'

describe('a new customer on the same tab', () => {
  beforeEach(() => sessionStorage.clear())

  it('gets no Premium purchase and no payment keys of the one before', () => {
    useAuthStore.getState().setSession({ accessToken: 'a', role: 'CUSTOMER' })
    usePremiumPurchaseStore.getState().setSubscriptionId('sub-of-a')
    paymentAttempt.save('premium', 'key-of-a')
    paymentAttempt.save('order-1', 'key-of-a-order')
    sessionStorage.setItem('other.item', 'stays')

    useAuthStore.getState().clearSession() // a signs out
    useAuthStore.getState().setSession({ accessToken: 'b', role: 'CUSTOMER' })

    expect(usePremiumPurchaseStore.getState().subscriptionId).toBeNull()
    expect(paymentAttempt.read('premium')).toBeNull()
    expect(paymentAttempt.read('order-1')).toBeNull()
    expect(sessionStorage.getItem('other.item')).toBe('stays')
  })

  it('keeps them while the same session goes on', () => {
    useAuthStore.getState().setSession({ accessToken: 'a', role: 'CUSTOMER' })
    paymentAttempt.save('premium', 'key-of-a')
    useAuthStore.getState().setRestoring('done')
    expect(paymentAttempt.read('premium')).toBe('key-of-a')
  })
})
