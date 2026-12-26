import { useState } from 'react'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { notificationService } from '../services/notificationService'

// Hook layer (FE-L03): marks one notice as read. Nothing changes before the backend has answered; then the store
// changes the notice and lowers the number on the bell.
//   onGone()   404: the notice is not there any more, e.g. an event notice after Premium has ended
// Any other failure stays here as `errorMessage`, next to the button.
export function useMarkAsRead({ onGone }) {
  const [isSaving, setIsSaving] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const markAsRead = async (notificationId) => {
    setIsSaving(true)
    setErrorMessage(null)
    try {
      await notificationService.markRead(notificationId)
      useNotificationStore.getState().markRead(notificationId)
    } catch (error) {
      if (error.code === 'NOTIFICATION_NOT_FOUND') onGone()
      else setErrorMessage(error.message)
    } finally {
      setIsSaving(false)
    }
  }

  return { markAsRead, isSaving, errorMessage }
}
