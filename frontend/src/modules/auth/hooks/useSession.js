import { selectIsSignedIn, selectRole, useAuthStore } from '../../../shared/state/authStore'

// Hook layer: the read-only view of the login session for UI code (FE-L05: UI reaches Shared state through hooks).
export function useSession() {
  const isSignedIn = useAuthStore(selectIsSignedIn)
  const role = useAuthStore(selectRole)
  return { isSignedIn, role }
}
