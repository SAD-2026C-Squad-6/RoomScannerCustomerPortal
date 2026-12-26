import { useCallback } from 'react'
import { useAuthStore } from '../../../shared/state/authStore'
import { membershipService } from '../services/membershipService'
import { saveMembership } from './useMembership'

// Hook layer (FE-L03): gives a function that reads the membership again and saves it, so the header is right.
// For pages: a module that gets 403 PREMIUM_REQUIRED can't import this one, so the page connects them (#46 §4.3).
// If the call fails, the header keeps what it showed; the backend still checks Premium on every request.
export function useReloadMembership() {
  return useCallback(async () => {
    const { generation } = useAuthStore.getState()
    try {
      const membership = await membershipService.getMine()
      // The customer signed out or changed account meanwhile: this answer is not theirs any more.
      if (useAuthStore.getState().generation === generation) saveMembership(membership)
    } catch {
      // nothing to show: the page already asks the customer to upgrade
    }
  }, [])
}
