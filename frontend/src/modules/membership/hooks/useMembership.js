import { useEffect, useState } from 'react'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { membershipService } from '../services/membershipService'

let latestAsked = 0
let latestSaved = 0

// Asks for the membership and writes it to Shared state. The Membership module is its only writer (FE-M03).
// Several parts of the page ask at the same time. An answer is not saved when a newer one is already in, or when the
// customer signed out or changed account meanwhile. If the call fails, it throws and nothing changes.
// signal (optional): once it is aborted, the answer is too late and is not saved.
export async function readMembership(signal) {
  const mine = ++latestAsked
  const { generation } = useAuthStore.getState()
  const membership = await membershipService.getMine()
  if (!signal?.aborted && mine > latestSaved && useAuthStore.getState().generation === generation) {
    latestSaved = mine
    const { membershipTier, activeTo } = membership
    useMembershipStore.getState().setMembership({ isPremium: membershipTier === 'PREMIUM', premiumEndsAt: activeTo })
  }
  return membership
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
    readMembership()
      .then((membership) => !ignore && setAnswer({ generation, membership }))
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
