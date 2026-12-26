import { useState } from 'react'
import { eventService } from '../services/eventService'

// Hook layer (FE-L03): saves or removes one favourite. It knows nothing about lists: it reports the result, and the
// list or the details page updates what it shows. Nothing changes before the backend has answered.
//   onChange(eventId, isFavorite)   saved
//   onGone(eventId)                 404: the event was cancelled in the meantime
//   onPremiumRequired()             403: Premium has ended
// Any other failure stays here as `errorMessage`, next to the button.
export function useFavorite({ onChange, onGone, onPremiumRequired }) {
  const [isSaving, setIsSaving] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const toggle = async ({ eventId, isFavorite }) => {
    setIsSaving(true)
    setErrorMessage(null)
    try {
      if (isFavorite) await eventService.removeFavorite(eventId)
      else await eventService.addFavorite(eventId)
      onChange(eventId, !isFavorite)
    } catch (error) {
      if (error.code === 'EVENT_NOT_FOUND') onGone(eventId)
      else if (error.code === 'PREMIUM_REQUIRED') onPremiumRequired()
      else setErrorMessage(error.message)
    } finally {
      setIsSaving(false)
    }
  }

  return { toggle, isSaving, errorMessage }
}
