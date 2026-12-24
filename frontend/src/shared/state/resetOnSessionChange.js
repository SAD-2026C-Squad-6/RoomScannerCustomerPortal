import { useAuthStore } from './authStore'

// Each customer-specific store empties itself on sign in, sign out and account switch (#44 §2.3).
// The Auth module never clears the other stores: each store keeps one writer (FE-M03).
export function resetOnSessionChange(reset) {
  useAuthStore.subscribe((state, previous) => {
    if (state.generation !== previous.generation) reset()
  })
}
