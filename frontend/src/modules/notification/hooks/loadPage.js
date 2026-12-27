import { useNotificationStore } from '../../../shared/state/notificationStore'
import { notificationService } from '../services/notificationService'

// Asks for one page of the inbox. If Premium ended while the answer was on its way, its event notices are left out:
// the answer is from before that moment and would bring them back.
export async function loadPage(filter, page) {
  const { eventsRemoved } = useNotificationStore.getState()
  const answer = await notificationService.getNotifications(filter, page)
  if (useNotificationStore.getState().eventsRemoved === eventsRemoved) return answer
  return { ...answer, items: answer.items.filter((notice) => notice.kind !== 'EVENT') }
}
