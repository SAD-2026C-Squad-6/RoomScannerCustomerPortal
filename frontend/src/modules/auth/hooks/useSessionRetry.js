import { restoreSession } from '../../../shared/http/session'
import { useAuthStore } from '../../../shared/state/authStore'
import { useSecondsLeft } from './useSecondsLeft'

// A failed bootstrap leaves the one-use ticket in the mounted result page.
export function useSessionRetry() {
  const wait = useAuthStore((state) => state.restoreWait)
  const secondsLeft = useSecondsLeft(wait)
  function retry() {
    if (secondsLeft === 0 && useAuthStore.getState().restoring === 'failed') return restoreSession()
  }
  return { retry, secondsLeft }
}
