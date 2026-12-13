import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'

// Shared state (FE-L05) · Booking draft: the hand-over from Booking to Payment.
// Booking writes it (useBookingQuote); Payment reads it and clears it only after a
// successful payment (FP5). Kept in sessionStorage so it survives the Stripe redirect.

export const useBookingDraftStore = create(
  persist(
    (set) => ({
      draft: null, // { orderId, subtotal, discount, total, expiresAt }
      setDraft: (draft) => set({ draft }),
      clearDraft: () => set({ draft: null }),
    }),
    {
      name: 'roomscanner.bookingDraft',
      storage: createJSONStorage(() => sessionStorage),
    },
  ),
)
