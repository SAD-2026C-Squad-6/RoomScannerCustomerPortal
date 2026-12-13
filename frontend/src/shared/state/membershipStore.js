import { create } from 'zustand'

// Shared state (FE-L05) · Membership status. Writer: Membership module only.
// Readers: Event, Profile, Security config. The backend still enforces Premium;
// this value only decides what the pages show.

export const useMembershipStore = create((set) => ({
  isPremium: false,
  premiumEndsAt: null,
  setMembership: ({ isPremium, premiumEndsAt = null }) => set({ isPremium, premiumEndsAt }),
  clearMembership: () => set({ isPremium: false, premiumEndsAt: null }),
}))

export const selectIsPremium = (state) => state.isPremium
