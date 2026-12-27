import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { resetOnSessionChange } from './resetOnSessionChange'

// Shared state (FE-L05) · Booking draft: the hand-over from Booking to Payment.
// Booking writes it (useBookingQuote); Payment reads it and clears it only after a
// successful payment (FP5). Kept in sessionStorage so it survives the Stripe redirect.

export const useBookingDraftStore = create(
  persist(
    (set) => ({
      draft: null, // null until a price is held; then the fields below
      // Only these fields are saved. A new field must be added here first.
      setDraft: ({
        orderId, expiresAt, // paying, and the countdown
        subtotal, discount, total, // the price
        // a copy of the stay, only for display
        providerId, roomId, providerName, roomName, checkIn, checkOut, nights, quantity, adults, children,
        roomLink, // "Back to room": path and search of the room page
      }) =>
        set({
          draft: {
            orderId, expiresAt,
            subtotal, discount, total,
            providerId, roomId, providerName, roomName, checkIn, checkOut, nights, quantity, adults, children,
            roomLink,
          },
        }),
      clearDraft: () => set({ draft: null }),
    }),
    {
      name: 'roomscanner.bookingDraft',
      storage: createJSONStorage(() => sessionStorage),
    },
  ),
)

resetOnSessionChange(() => useBookingDraftStore.getState().clearDraft())
