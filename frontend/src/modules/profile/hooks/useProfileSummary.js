import { useEffect, useRef } from 'react'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useProfileStore } from '../../../shared/state/profileStore'
import { profileService } from '../services/profileService'

// Hook layer (FE-L03): the header's email and avatar. Loads once per signed-in customer, and once more when the
// avatar link has expired. If it fails, the header simply shows a letter.
export function useProfileSummary() {
  const { isSignedIn, role } = useSession()
  const generation = useAuthStore((state) => state.generation)
  const avatarFailed = useProfileStore((state) => state.avatarFailed)
  const reloadedFor = useRef(null) // the session whose avatar was already reloaded
  const isCustomer = isSignedIn && role === 'CUSTOMER' // an admin has no customer profile

  useEffect(() => {
    if (!isCustomer) return
    if (avatarFailed) {
      if (reloadedFor.current === generation) return
      reloadedFor.current = generation
    }
    profileService
      .getMe()
      .then((profile) => {
        if (useAuthStore.getState().generation === generation) useProfileStore.getState().setSummary(profile)
      })
      .catch(() => {})
  }, [isCustomer, generation, avatarFailed])
}
