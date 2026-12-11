import { create } from 'zustand'

// Shared state (FE-L05) · Notifications. Writer: Notification module only.
// Reader: Booking (reloads "My bookings" on booking notifications).
// The inbox (GET /notifications) is the source of truth; pushed items are only added on top.

export const useNotificationStore = create((set) => ({
  items: [],
  unreadCount: 0,
  replaceAll: (items, unreadCount) => set({ items, unreadCount }),
  addPushed: (notification) =>
    set((state) =>
      state.items.some((n) => n.notificationId === notification.notificationId)
        ? state
        : { items: [notification, ...state.items], unreadCount: state.unreadCount + 1 },
    ),
  // Lowers unreadCount only when the item exists and was still unread,
  // so marking the same notice twice does not count it twice.
  markRead: (notificationId) =>
    set((state) => {
      const target = state.items.find((n) => n.notificationId === notificationId)
      if (!target || target.read) return state
      return {
        items: state.items.map((n) => (n.notificationId === notificationId ? { ...n, read: true } : n)),
        unreadCount: Math.max(0, state.unreadCount - 1),
      }
    }),
}))
