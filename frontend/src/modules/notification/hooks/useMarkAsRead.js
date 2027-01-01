import { useState } from 'react'
import { useAuthStore } from '../../../shared/state/authStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { notificationService } from '../services/notificationService'
import { refreshUnreadCount } from './refreshUnreadCount'

// Hook layer (FE-L03): marks one notice as read. Nothing changes before the backend has answered; then the store
// changes the notice and lowers the number on the bell, and the number is asked again: that also drops an older answer
// that is still on its way and would raise it again.
//   onGone()   404: the notice is not there any more, e.g. an event notice after Premium has ended
// Any other failure stays here as `errorMessage`, next to the button. An answer for a customer who has signed out
// meanwhile is dropped.
export function useMarkAsRead({ onGone }) {
  const [isSaving, setIsSaving] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const markAsRead = async (notificationId) => {
    const { generation } = useAuthStore.getState()
    const isSameCustomer = () => useAuthStore.getState().generation === generation
    setIsSaving(true)
    setErrorMessage(null)
    try {
      await notificationService.markRead(notificationId)
      if (!isSameCustomer()) return
      useNotificationStore.getState().markRead(notificationId)
      refreshUnreadCount()
    } catch (error) {
      if (!isSameCustomer()) return
      if (error.code === 'NOTIFICATION_NOT_FOUND') onGone()
      else setErrorMessage(error.message)
    } finally {
      setIsSaving(false)
    }
  }

  return { markAsRead, isSaving, errorMessage }
}
