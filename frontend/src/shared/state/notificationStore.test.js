import { beforeEach, describe, expect, it } from 'vitest'
import { useNotificationStore } from './notificationStore'

const unread = { notificationId: 'n1', read: false }
const alreadyRead = { notificationId: 'n2', read: true }

describe('notificationStore', () => {
  beforeEach(() => useNotificationStore.getState().replaceAll([unread, alreadyRead], 1))

  it('lowers unreadCount once when an unread notice is marked read', () => {
    useNotificationStore.getState().markRead('n1')
    useNotificationStore.getState().markRead('n1')
    expect(useNotificationStore.getState().unreadCount).toBe(0)
  })

  it('does not lower unreadCount for a notice that was already read', () => {
    useNotificationStore.getState().markRead('n2')
    expect(useNotificationStore.getState().unreadCount).toBe(1)
  })

  it('does not lower unreadCount for an unknown notice', () => {
    useNotificationStore.getState().markRead('missing')
    expect(useNotificationStore.getState().unreadCount).toBe(1)
  })

  it('ignores a pushed notice that is already in the list', () => {
    useNotificationStore.getState().addPushed({ notificationId: 'n1', read: false })
    expect(useNotificationStore.getState().items).toHaveLength(2)
    expect(useNotificationStore.getState().unreadCount).toBe(1)
  })
})
