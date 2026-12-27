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

  it('merges a page: no notice twice, newest first, and the number on the bell stays', () => {
    const at = (day) => `2026-12-${day}T08:00:00Z`
    const notice = (notificationId, day) => ({ notificationId, readAt: null, createdAt: at(day) })
    useNotificationStore.getState().replaceAll([notice('new', 12), notice('old', 10)], 2)
    useNotificationStore.getState().merge([notice('newest', 13), { ...notice('new', 12), title: 'Changed' }, notice('middle', 11)])
    const { items, unreadCount } = useNotificationStore.getState()
    expect(items.map((n) => n.notificationId)).toEqual(['newest', 'new', 'middle', 'old'])
    expect(items[1].title).toBe('Changed')
    expect(unreadCount).toBe(2)
  })

  it('merges the read time: a read notice stays read, and one read in another tab becomes read', () => {
    useNotificationStore.getState().merge([
      { notificationId: 'n1', readAt: '2026-12-12T09:00:00Z' },
      { notificationId: 'n2', readAt: null },
    ])
    const readAt = Object.fromEntries(useNotificationStore.getState().items.map((n) => [n.notificationId, n.readAt]))
    expect(readAt).toEqual({ n1: '2026-12-12T09:00:00Z', n2: alreadyRead.readAt })
  })

  it('removes only the event notices', () => {
    useNotificationStore.getState().replaceAll([{ notificationId: 'e', kind: 'EVENT' }, { notificationId: 'b', kind: 'BOOKING' }], 1)
    useNotificationStore.getState().removeEvents()
    expect(useNotificationStore.getState().items.map((n) => n.notificationId)).toEqual(['b'])
  })
})
