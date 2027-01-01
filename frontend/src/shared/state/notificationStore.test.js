import { beforeEach, describe, expect, it } from 'vitest'
import { useAuthStore } from './authStore'
import { useNotificationStore } from './notificationStore'

// Fixtures use the contract's Notification shape: readAt is a date-time, or null while unread.
const unread = { notificationId: 'n1', readAt: null }
const alreadyRead = { notificationId: 'n2', readAt: '2026-12-10T08:00:00Z' }

describe('notificationStore', () => {
  beforeEach(() => {
    useNotificationStore.getState().clear()
    useNotificationStore.getState().replaceAll([unread, alreadyRead], 1)
  })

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

  it('puts a live notice in its place, newest first, also when it arrives late', () => {
    const { clear, addPushed } = useNotificationStore.getState()
    const notice = (notificationId, hour) => ({ notificationId, readAt: null, createdAt: `2026-12-12T${hour}:00:00Z` })
    clear()
    addPushed(notice('newer', 12))
    addPushed({ ...notice('late', 10), readAt: '2026-12-12T11:00:00Z' })
    addPushed(notice('middle', 11))
    const { items, unreadCount } = useNotificationStore.getState()
    expect(items.map((n) => n.notificationId)).toEqual(['newer', 'middle', 'late'])
    expect(unreadCount).toBe(2) // the late one was already read
  })

  it('sorts notices of the same millisecond like the inbox (9a): by microseconds, then by notificationId', () => {
    const { clear, addPushed, merge } = useNotificationStore.getState()
    const notice = (notificationId, time) => ({ notificationId, readAt: null, createdAt: `2026-12-12T10:00:00${time}Z` })
    const ids = () => useNotificationStore.getState().items.map((n) => n.notificationId)
    clear()
    addPushed(notice('02', '.123456'))
    addPushed(notice('01', '.123456'))
    addPushed(notice('00', '.123457'))
    addPushed(notice('09', '.123'))
    expect(ids()).toEqual(['00', '02', '01', '09'])
    merge([notice('03', '.123456')])
    expect(ids()).toEqual(['00', '03', '02', '01', '09'])
  })

  it('merges the read time: a read notice stays read, and one read in another tab becomes read', () => {
    useNotificationStore.getState().merge([
      { notificationId: 'n1', readAt: '2026-12-12T09:00:00Z' },
      { notificationId: 'n2', readAt: null },
    ])
    const readAt = Object.fromEntries(useNotificationStore.getState().items.map((n) => [n.notificationId, n.readAt]))
    expect(readAt).toEqual({ n1: '2026-12-12T09:00:00Z', n2: alreadyRead.readAt })
  })

  describe('after a notice was marked as read', () => {
    const readAt = '2026-12-12T09:00:00Z'
    const readAtOf = (id) => useNotificationStore.getState().items.find((n) => n.notificationId === id)?.readAt
    beforeEach(() => useNotificationStore.getState().markRead('n1', readAt))

    it('stays read when an older answer replaces the list', () => {
      useNotificationStore.getState().replaceAll([unread], 0)
      expect(readAtOf('n1')).toBe(readAt)
    })

    it('stays read when it had left the list and comes back with an older page', () => {
      useNotificationStore.getState().replaceAll([], 0)
      useNotificationStore.getState().merge([unread])
      expect(readAtOf('n1')).toBe(readAt)
    })

    it('stays read, and does not raise the bell, when it had left the list and arrives live', () => {
      useNotificationStore.getState().replaceAll([], 0)
      useNotificationStore.getState().addPushed(unread)
      expect(readAtOf('n1')).toBe(readAt)
      expect(useNotificationStore.getState().unreadCount).toBe(0)
    })

    it('is forgotten when another customer signs in', () => {
      useAuthStore.getState().setSession({ accessToken: 'another-customer', role: 'CUSTOMER' })
      useNotificationStore.getState().merge([unread])
      expect(readAtOf('n1')).toBeNull()
    })
  })

  it('removes only the event notices', () => {
    useNotificationStore.getState().replaceAll([{ notificationId: 'e', kind: 'EVENT' }, { notificationId: 'b', kind: 'BOOKING' }], 1)
    useNotificationStore.getState().removeEvents()
    expect(useNotificationStore.getState().items.map((n) => n.notificationId)).toEqual(['b'])
  })

  it('takes the number away with the event notices, but not again after a failed membership check', () => {
    const { removeEvents, setMembershipKnown, setUnreadCount } = useNotificationStore.getState()
    setMembershipKnown(true)
    setUnreadCount(2)
    removeEvents()
    expect(useNotificationStore.getState().unreadCount).toBe(0)
    setMembershipKnown(false)
    setUnreadCount(1) // a new booking notice
    removeEvents()
    expect(useNotificationStore.getState().unreadCount).toBe(1)
  })

  it('counts by itself after the number was taken away, until the backend gives a new one', () => {
    const { removeEvents, addPushed, markRead, setUnreadCount } = useNotificationStore.getState()
    const number = () => useNotificationStore.getState().unreadCount
    removeEvents() // n1 is still in the list and unread
    addPushed({ notificationId: 'n3', readAt: null })
    addPushed({ notificationId: 'n4', readAt: '2026-12-12T09:00:00Z' })
    expect(number()).toBe(1)
    markRead('n1')
    expect(number()).toBe(1)
    markRead('n3')
    expect(number()).toBe(0)
    setUnreadCount(4)
    addPushed({ notificationId: 'n5', readAt: null })
    expect(number()).toBe(5)
  })
})
