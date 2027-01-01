import { create } from 'zustand'
import { resetOnSessionChange } from './resetOnSessionChange'

// Shared state (FE-L05) · Notifications. Writer: Notification module only.
// Reader: Booking (reloads "My bookings" on booking notifications).
// The inbox (GET /notifications) is the source of truth; pushed items are only added on top.
//
// Items keep the contract's Notification shape (Internal §9): `readAt` is a date-time, or null while unread.
const isUnread = (notification) => notification.readAt == null
// The same order as the inbox (9a): createdAt, then notificationId. Date.parse only knows milliseconds, the backend sends
// microseconds, so the digits after the second are compared too.
const orderInSecond = (n) => `${(/\.(\d+)/.exec(n.createdAt)?.[1] ?? '').padEnd(9, '0')} ${n.notificationId}`
const newestFirst = (a, b) =>
  Date.parse(b.createdAt) - Date.parse(a.createdAt) || (orderInSecond(a) < orderInSecond(b) ? 1 : -1)

// Once we know that a notice was read, it stays read: an answer or a live notice from before that moment may still say
// "unread". The times are kept apart from the list, because a read notice can leave the list (Unread) and come back.
function keepRead(notices, known) {
  const readTimes = { ...known }
  const items = notices.map((notice) => {
    const readAt = (readTimes[notice.notificationId] ??= notice.readAt ?? null)
    return { ...notice, readAt }
  })
  return { items, readTimes }
}

// While the bell counts by itself (countedIds), its number is always how many of those notices are still unread.
const withOwnCount = (state) => ({
  ...state,
  unreadCount: state.countedIds.filter((id) => state.readTimes[id] == null).length,
})

export const useNotificationStore = create((set) => ({
  items: [],
  readTimes: {}, // notificationId → readAt, or null while unread
  unreadCount: 0,
  // null: unreadCount is the backend's number. A list: that number is gone (removeEvents), so the bell counts by itself,
  // and these are the notices it counts. An older unread notice is not among them, so reading it changes nothing.
  countedIds: null,
  // Did the last membership check work? true, false, or null: not checked yet. Event notices are only shown with true.
  // With false the bell doesn't take a new number either (refreshUnreadCount).
  isMembershipKnown: null,
  eventsRemoved: 0, // how often removeEvents() ran: an answer that was asked for before it is out of date
  setUnreadCount: (unreadCount) => set({ unreadCount, countedIds: null }), // the backend's number
  setMembershipKnown: (isMembershipKnown) => set({ isMembershipKnown }),
  clear: () => set({ items: [], readTimes: {}, unreadCount: 0, countedIds: null, isMembershipKnown: null }),
  replaceAll: (notices, unreadCount) => set((state) => ({ ...keepRead(notices, state.readTimes), unreadCount })),
  // Live notices can arrive in another order than they were made.
  addPushed: (notification) =>
    set((state) => {
      const id = notification.notificationId
      const isInList = state.items.some((n) => n.notificationId === id)
      const list = isInList ? {} : keepRead([notification, ...state.items].sort(newestFirst), state.readTimes)
      // The inbox may have brought it a moment earlier: then the bell still has to count it.
      if (state.countedIds) return withOwnCount({ ...state, ...list, countedIds: [...new Set([...state.countedIds, id])] })
      if (isInList) return state
      return { ...list, unreadCount: state.unreadCount + (list.readTimes[id] == null ? 1 : 0) }
    }),
  // Adds a page of the inbox to the notices we have: no notice twice, newest first. The page has the newer data. The
  // bell's number stays: the page doesn't say how many are unread in total. Only a notice that the bell counts by itself
  // and that was read somewhere else goes off.
  merge: (notices) =>
    set((state) => {
      const byId = new Map(state.items.map((n) => [n.notificationId, n]))
      for (const notice of notices) byId.set(notice.notificationId, notice)
      const list = keepRead([...byId.values()].sort(newestFirst), state.readTimes)
      return state.countedIds ? withOwnCount({ ...state, ...list }) : list
    }),
  // Premium has ended or can't be checked. The bell's number counted the event notices too, so it is gone until it has been
  // asked again. After a failed check that has happened already: the number has only counted other new notices since then,
  // so it stays.
  removeEvents: () =>
    set((state) => ({
      items: state.items.filter((n) => n.kind !== 'EVENT'),
      ...(state.isMembershipKnown !== false && { unreadCount: 0, countedIds: [] }),
      eventsRemoved: state.eventsRemoved + 1,
    })),
  // Lowers unreadCount only when the item exists and was still unread,
  // so marking the same notice twice does not count it twice.
  markRead: (notificationId, readAt = new Date().toISOString()) =>
    set((state) => {
      const target = state.items.find((n) => n.notificationId === notificationId)
      if (target && !isUnread(target)) return state
      const list = keepRead(state.items, { ...state.readTimes, [notificationId]: state.readTimes[notificationId] ?? readAt })
      if (state.countedIds) return withOwnCount({ ...state, ...list })
      return { ...list, unreadCount: Math.max(0, state.unreadCount - (target ? 1 : 0)) }
    }),
}))

resetOnSessionChange(() => useNotificationStore.getState().clear())
