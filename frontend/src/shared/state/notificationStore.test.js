import { beforeEach, describe, expect, it } from 'vitest'
import { useNotificationStore } from './notificationStore'

// Fixtures use the contract's Notification shape: readAt is a date-time, or null while unread.
const unread = { notificationId: 'n1', readAt: null }
const alreadyRead = { notificationId: 'n2', readAt: '2026-12-10T08:00:00Z' }

describe('notificationStore', () => {
  beforeEach(() => useNotificationStore.getState().replaceAll([unread, alreadyRead], 1))

  it('lowers unreadCount once when an unread notice is marked read, and sets readAt', () => {
    useNotificationStore.getState().markRead('n1', '2026-12-12T09:00:00Z')
    useNotificationStore.getState().markRead('n1')
    const { items, unreadCount } = useNotificationStore.getState()
    expect(unreadCount).toBe(0)
    expect(items.find((n) => n.notificationId === 'n1').readAt).toBe('2026-12-12T09:00:00Z')
  })

  it('does not lower unreadCount for a notice that was already read (readAt set)', () => {
    useNotificationStore.getState().markRead('n2')
    expect(useNotificationStore.getState().unreadCount).toBe(1)
  })

  it('does not lower unreadCount for an unknown notice', () => {
    useNotificationStore.getState().markRead('missing')
    expect(useNotificationStore.getState().unreadCount).toBe(1)
  })

  it('ignores a pushed notice that is already in the list', () => {
    useNotificationStore.getState().addPushed({ notificationId: 'n1', readAt: null })
    expect(useNotificationStore.getState().items).toHaveLength(2)
    expect(useNotificationStore.getState().unreadCount).toBe(1)
  })

  it('counts a pushed notice as unread only when its readAt is null', () => {
    useNotificationStore.getState().addPushed({ notificationId: 'n3', readAt: null })
    useNotificationStore.getState().addPushed({ notificationId: 'n4', readAt: '2026-12-12T09:00:00Z' })
    expect(useNotificationStore.getState().unreadCount).toBe(2)
  })
})
