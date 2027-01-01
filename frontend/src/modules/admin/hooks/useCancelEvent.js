import { useState } from 'react'
import { adminEventService } from '../services/adminEventService'

// Hook layer (FE-L03): cancels one event (PUT with status CANCELLED and the version last read, contract 5b).
// Events are never deleted: favourites and sent notices keep their event. Asked twice: the first press only asks.
export function useCancelEvent(event, { onCancelled, onStale }) {
  const [isAsking, setIsAsking] = useState(false)
  const [isCancelling, setIsCancelling] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const confirm = async () => {
    setIsCancelling(true)
    setErrorMessage(null)
    try {
      onCancelled(await adminEventService.update(event.eventId, { version: event.version, status: 'CANCELLED' }))
    } catch (error) {
      if (error.code === 'VERSION_CONFLICT' || error.code === 'EVENT_NOT_FOUND') {
        onStale('This event was changed meanwhile. Check it again before cancelling.')
      } else {
        setErrorMessage(error.message)
      }
    } finally {
      setIsCancelling(false)
      setIsAsking(false)
    }
  }

  return { isAsking, ask: () => setIsAsking(true), keep: () => setIsAsking(false), confirm, isCancelling, errorMessage }
}
