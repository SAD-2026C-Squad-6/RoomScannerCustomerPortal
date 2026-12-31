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

export const useNotificationStore = create((set) => ({
  items: [],
  readTimes: {}, // notificationId → readAt, or null while unread
  unreadCount: 0,
  isMembershipKnown: false, // did the last membership check work? Without it no event notice is shown
  eventsRemoved: 0, // how often removeEvents() ran: an answer that was asked for before it is out of date
  setUnreadCount: (unreadCount) => set({ unreadCount }), // the bell, before the inbox is opened
  setMembershipKnown: (isMembershipKnown) => set({ isMembershipKnown }),
  clear: () => set({ items: [], readTimes: {}, unreadCount: 0, isMembershipKnown: false }),
  replaceAll: (notices, unreadCount) => set((state) => ({ ...keepRead(notices, state.readTimes), unreadCount })),
  // Live notices can arrive in another order than they were made.
  addPushed: (notification) =>
    set((state) => {
      const id = notification.notificationId
      if (state.items.some((n) => n.notificationId === id)) return state
      const list = keepRead([notification, ...state.items].sort(newestFirst), state.readTimes)
      return { ...list, unreadCount: state.unreadCount + (list.readTimes[id] == null ? 1 : 0) }
    }),
  // Adds a page of the inbox to the notices we have: no notice twice, newest first. The page has the newer data. The
  // bell's number stays: the page doesn't say how many are unread in total.
  merge: (notices) =>
    set((state) => {
      const byId = new Map(state.items.map((n) => [n.notificationId, n]))
      for (const notice of notices) byId.set(notice.notificationId, notice)
      return keepRead([...byId.values()].sort(newestFirst), state.readTimes)
    }),
  // Premium has ended or can't be checked. The bell's number counted the event notices too, so it is gone until it has been
  // asked again.
  removeEvents: () =>
    set((state) => ({
      items: state.items.filter((n) => n.kind !== 'EVENT'),
      unreadCount: 0,
      eventsRemoved: state.eventsRemoved + 1,
    })),
  // Lowers unreadCount only when the item exists and was still unread,
  // so marking the same notice twice does not count it twice.
  markRead: (notificationId, readAt = new Date().toISOString()) =>
    set((state) => {
      const target = state.items.find((n) => n.notificationId === notificationId)
      if (target && !isUnread(target)) return state
      return {
        ...keepRead(state.items, { ...state.readTimes, [notificationId]: state.readTimes[notificationId] ?? readAt }),
        unreadCount: Math.max(0, state.unreadCount - (target ? 1 : 0)),
      }
    }),
}))

resetOnSessionChange(() => useNotificationStore.getState().clear())
