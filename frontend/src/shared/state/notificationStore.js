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
  markRead: (notificationId) =>
    set((state) => ({
      items: state.items.map((n) => (n.notificationId === notificationId ? { ...n, read: true } : n)),
      unreadCount: Math.max(0, state.unreadCount - 1),
    })),
}))
