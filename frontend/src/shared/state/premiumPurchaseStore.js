import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { resetOnSessionChange } from './resetOnSessionChange'

// Shared state (FE-L05) · The Premium purchase started in this tab: the hand-over from Payment to Membership.
// Payment writes it (usePaymentCheckout); Membership reads it on /premium/result, to show only the result of this
// purchase and never of another one (contract 5a). In sessionStorage, so it survives the Stripe redirect.

export const usePremiumPurchaseStore = create(
  persist(
    (set) => ({
      subscriptionId: null,
      setSubscriptionId: (subscriptionId) => set({ subscriptionId }),
    }),
    { name: 'roomscanner.premiumPurchase', storage: createJSONStorage(() => sessionStorage) },
  ),
)

// Another customer on the same tab never sees this customer's purchase.
resetOnSessionChange(() => usePremiumPurchaseStore.getState().setSubscriptionId(null))
