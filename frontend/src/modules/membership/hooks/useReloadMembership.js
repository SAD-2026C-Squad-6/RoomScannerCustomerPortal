import { useCallback } from 'react'
import { readMembership } from './useMembership'

// Hook layer (FE-L03): gives a function that reads the membership again and saves it, so the header is right.
// For pages: a module that gets 403 PREMIUM_REQUIRED can't import this one, so the page connects them (#46 §4.3).
// Gives back whether the check worked. If it failed, the header keeps what it showed; the backend still checks Premium
// on every request.
// signal (optional): see readMembership.
export function useReloadMembership() {
  return useCallback(async (signal) => {
    try {
      await readMembership(signal)
      return true
    } catch {
      return false // nothing to show: the page already asks the customer to upgrade
    }
  }, [])
}
