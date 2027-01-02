import { beforeEach, describe, expect, it } from 'vitest'
import { useAuthStore } from './authStore'
import { useBookingDraftStore } from './bookingDraftStore'
import { useMembershipStore } from './membershipStore'
import { usePremiumPurchaseStore } from './premiumPurchaseStore'
import { useProfileStore } from './profileStore'

// The real stores empty themselves when the session changes (#44 §2.3, PR #108 review), so the next customer on the
// same tab never sees the last one's data. A new access token for the same session (refresh) keeps them.

function fillStores() {
  useProfileStore.getState().setSummary({ email: 'liv.parker@example.com', avatarUrl: '/a.png' })
  useMembershipStore.getState().setMembership({ isPremium: true, premiumEndsAt: '2027-12-01' })
  usePremiumPurchaseStore.getState().setSubscriptionId('sub-1')
  useBookingDraftStore.getState().setDraft({ orderId: 'o-1' })
}

const isEmpty = () => {
  expect(useProfileStore.getState().email).toBeNull()
  expect(useMembershipStore.getState().isPremium).toBe(false)
  expect(usePremiumPurchaseStore.getState().subscriptionId).toBeNull()
  expect(useBookingDraftStore.getState().draft).toBeNull()
}

describe('stores on a session change', () => {
  beforeEach(() => {
    sessionStorage.clear()
    useAuthStore.getState().setSession({ accessToken: 't1', role: 'CUSTOMER' })
  })

  it('empty on sign-out', () => {
    fillStores()
    useAuthStore.getState().clearSession()
    isEmpty()
  })

  it('empty when another account signs in on the same tab', () => {
    fillStores()
    useAuthStore.getState().setSession({ accessToken: 't2', role: 'CUSTOMER' })
    isEmpty()
  })

  it('stay after a refresh of the same session', () => {
    fillStores()
    const { generation } = useAuthStore.getState()
    useAuthStore.getState().applyRefresh(generation, { accessToken: 't1b', role: 'CUSTOMER' })
    expect(useProfileStore.getState().email).toBe('liv.parker@example.com')
    expect(useMembershipStore.getState().isPremium).toBe(true)
    expect(useBookingDraftStore.getState().draft).toEqual({ orderId: 'o-1' })
  })
})
