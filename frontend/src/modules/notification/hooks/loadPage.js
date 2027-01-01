import { useNotificationStore } from '../../../shared/state/notificationStore'
import { notificationService } from '../services/notificationService'
import { maySee } from './eventAccess'

// Asks for one page of the inbox, and remembers from when it is: eventsRemoved goes up each time the event notices are
// taken away.
export async function loadPage(filter, page) {
  const { eventsRemoved } = useNotificationStore.getState()
  const answer = await notificationService.getNotifications(filter, page)
  return { ...answer, eventsRemoved }
}

// Were the event notices taken away since this page was asked for? Then the ones in it are out of date.
export const hasOldEvents = (page) => useNotificationStore.getState().eventsRemoved !== page.eventsRemoved

// The page, or a new one when its event notices are out of date although the customer may see them again: one membership
// check failed and the next one worked. `load` asks for the same page. Without this the list would stay without them.
export async function renewIfOld(page, load) {
  let newest = page
  while (hasOldEvents(newest) && maySee({ kind: 'EVENT' })) newest = await load()
  return newest
}

// The notices of a page that may go into the store. Ask right before saving them: the page may have waited for the
// membership check, and Premium can end and start again in that time.
export const noticesToShow = (page) =>
  page.items.filter((notice) => maySee(notice) && !(notice.kind === 'EVENT' && hasOldEvents(page)))
