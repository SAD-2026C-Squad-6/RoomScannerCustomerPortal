import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { authService } from '../services/authService'
import { signOut } from '../services/signOut'

export function useGoogleStart() {
  const { isSignedIn } = useSession()
  const restoring = useAuthStore((state) => state.restoring)
  const busy = useAuthStore((state) => state.signOut !== null)

  async function switchAccount() {
    if (!busy && (await signOut())) window.location.assign(authService.googleUrl)
  }

  return { isSignedIn, restoring, busy, switchAccount, url: authService.googleUrl }
}
