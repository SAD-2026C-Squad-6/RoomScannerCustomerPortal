import { useState } from 'react'
import { markGoogleRestart } from '../../../shared/http/ssoArrival'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { authService } from '../services/authService'
import { signOut } from '../services/signOut'

export function useGoogleStart() {
  const { isSignedIn } = useSession()
  const restoring = useAuthStore((state) => state.restoring)
  const busy = useAuthStore((state) => state.signOut !== null)
  const needsRestart = useAuthStore((state) => state.restoreUnknown || state.googleRestart)
  const [storageBlocked, setStorageBlocked] = useState(false)

  function restart() {
    if (!markGoogleRestart(window)) {
      setStorageBlocked(true)
      return
    }
    authService.startGoogle()
  }

  async function switchAccount() {
    if (!busy && (await signOut('google'))) authService.startGoogle()
  }

  return { isSignedIn, restoring, busy, switchAccount, url: authService.googleUrl, needsRestart, restart, storageBlocked }
}
