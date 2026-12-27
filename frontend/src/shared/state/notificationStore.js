import { create } from 'zustand'
import { resetOnSessionChange } from './resetOnSessionChange'

// Shared state (FE-L05) · Notifications. Writer: Notification module only.
// Reader: Booking (reloads "My bookings" on booking notifications).
// The inbox (GET /notifications) is the source of truth; pushed items are only added on top.
//
// Items keep the contract's Notification shape (Internal §9): `readAt` is a date-time, or null while unread.
const isUnread = (notification) => notification.readAt == null
const newestFirst = (a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt)

export const useNotificationStore = create((set) => ({
  items: [],
  unreadCount: 0,
  eventsRemoved: 0, // how often removeEvents() ran: an answer that was asked for before it is out of date
  setUnreadCount: (unreadCount) => set({ unreadCount }), // the bell, before the inbox is opened
  replaceAll: (items, unreadCount) => set({ items, unreadCount }),
  addPushed: (notification) =>
    set((state) =>
      state.items.some((n) => n.notificationId === notification.notificationId)
        ? state
        : {
            items: [notification, ...state.items],
            unreadCount: state.unreadCount + (isUnread(notification) ? 1 : 0),
          },
    ),
  // Adds a page of the inbox to the notices we have: no notice twice, newest first. The page has the newer data, but a
  // notice we know as read stays read. The bell's number stays: the page doesn't say how many are unread in total.
  merge: (notices) =>
    set((state) => {
      const byId = new Map(state.items.map((n) => [n.notificationId, n]))
      for (const notice of notices) {
        const known = byId.get(notice.notificationId)
        byId.set(notice.notificationId, { ...notice, readAt: known?.readAt ?? notice.readAt })
      }
      return { items: [...byId.values()].sort(newestFirst) }
    }),
  // Premium has ended: the backend hides the event notices too. The bell's number has to be asked again.
  removeEvents: () =>
    set((state) => ({ items: state.items.filter((n) => n.kind !== 'EVENT'), eventsRemoved: state.eventsRemoved + 1 })),
  // Lowers unreadCount only when the item exists and was still unread,
  // so marking the same notice twice does not count it twice.
  markRead: (notificationId, readAt = new Date().toISOString()) =>
    set((state) => {
      const target = state.items.find((n) => n.notificationId === notificationId)
      if (!target || !isUnread(target)) return state
      return {
        items: state.items.map((n) => (n.notificationId === notificationId ? { ...n, readAt } : n)),
        unreadCount: Math.max(0, state.unreadCount - 1),
      }
    }),
}))

resetOnSessionChange(() => useNotificationStore.getState().replaceAll([], 0))
