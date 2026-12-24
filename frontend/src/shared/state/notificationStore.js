import { create } from 'zustand'
import { resetOnSessionChange } from './resetOnSessionChange'

// Shared state (FE-L05) · Notifications. Writer: Notification module only.
// Reader: Booking (reloads "My bookings" on booking notifications).
// The inbox (GET /notifications) is the source of truth; pushed items are only added on top.
//
// Items keep the contract's Notification shape (Internal §9): `readAt` is a date-time, or null while unread.
const isUnread = (notification) => notification.readAt == null

export const useNotificationStore = create((set) => ({
  items: [],
  unreadCount: 0,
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
