import { useEffect, useState } from 'react'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { membershipService } from '../services/membershipService'

// Writes the membership to Shared state. The Membership module is its only writer (FE-M03).
export function saveMembership({ membershipTier, activeTo }) {
  useMembershipStore.getState().setMembership({ isPremium: membershipTier === 'PREMIUM', premiumEndsAt: activeTo })
}

// Hook layer (FE-L03): the signed-in customer's membership. status: 'guest' | 'loading' | 'success' | 'error'
export function useMembership() {
  const { isSignedIn, role } = useSession()
  const generation = useAuthStore((state) => state.generation)
  const isCustomer = isSignedIn && role === 'CUSTOMER' // an admin has no membership
  const [reloadKey, setReloadKey] = useState(0)
  const [answer, setAnswer] = useState(null) // { generation, membership } or { generation, failed: true }

  useEffect(() => {
    if (!isCustomer) return undefined
    let ignore = false
    membershipService
      .getMine()
      .then((membership) => {
        if (ignore || useAuthStore.getState().generation !== generation) return
        saveMembership(membership)
        setAnswer({ generation, membership })
      })
      .catch(() => !ignore && setAnswer({ generation, failed: true }))
    return () => {
      ignore = true
    }
  }, [isCustomer, generation, reloadKey])

  const reload = () => {
    setAnswer(null)
    setReloadKey((key) => key + 1)
  }
  if (!isCustomer) return { membership: null, status: 'guest', reload }
  // An answer for an earlier session is never shown.
  const current = answer?.generation === generation ? answer : null
  if (!current) return { membership: null, status: 'loading', reload }
  return { membership: current.membership ?? null, status: current.failed ? 'error' : 'success', reload }
}
