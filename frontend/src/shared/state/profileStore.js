import { create } from 'zustand'
import { resetOnSessionChange } from './resetOnSessionChange'

// Shared state (FE-L05) · The email and avatar in the header. Writer: Profile module only. Reader: UserMenu (Auth).
// Never the birthday or passport, and never in browser storage.

const empty = { email: null, avatarUrl: null, avatarFailed: false }

export const useProfileStore = create((set) => ({
  ...empty,
  setSummary: ({ email, avatarUrl }) => set({ email, avatarUrl, avatarFailed: false }),
  setAvatarUrl: (avatarUrl) => set({ avatarUrl, avatarFailed: false }),
  // The avatar link is signed and lasts 15 minutes. UserMenu reports an image that does not load.
  reportAvatarFailed: () => set({ avatarFailed: true }),
  clearProfile: () => set(empty),
}))

resetOnSessionChange(() => useProfileStore.getState().clearProfile())
