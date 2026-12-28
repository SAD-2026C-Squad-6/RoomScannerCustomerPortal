import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { resetEventMocks, setMockPremium } from './events'
import { resetNotificationMocks } from './notifications'

// The notification mocks must answer like the API contract (Internal 9a and 9a.1).

const AUTH = JSON.stringify({ type: 'auth', accessToken: 'mock-access-token' })

const list = (params) => httpClient.get(API_PATHS.notifications.list, { params })
const markRead = (id) => httpClient.post(API_PATHS.notifications.read(id))

describe('notification mocks', () => {
  let socket = null

  // Opens the socket, sends one message, and gives back the next `count` answers.
  function sendAndReceive(message, count) {
    socket = new WebSocket(`ws://localhost:3000${API_PATHS.notifications.socket}`)
    const received = []
    return new Promise((resolve) => {
      socket.onopen = () => socket.send(message)
      socket.onmessage = ({ data }) => {
        received.push(JSON.parse(data))
        if (received.length === count) resolve(received)
      }
    })
  }

  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetEventMocks() // Premium again
    resetNotificationMocks()
  })

  afterEach(() => {
    socket?.close()
    socket = null
  })

  it('lists one notice of each kind, newest first', async () => {
    const { items, total } = await list()
    expect(items.map((item) => item.kind)).toEqual(['BOOKING', 'EVENT', 'SUBSCRIPTION'])
    expect(total).toBe(3)
  })

  it('gives an event notice its event, two hotels and a search link', async () => {
    const notice = (await list()).items[1]
    expect(notice.event).toMatchObject({ cityId: 'AU-SYD' })
    expect(notice.suggestions.map((hotel) => hotel.overallRating)).toEqual([4.6, null])
    expect(notice.searchLink).toBe('/search?cityId=AU-SYD')
  })

  it('counts the unread notices, one less after marking one as read', async () => {
    await expect(list({ unreadOnly: true })).resolves.toMatchObject({ total: 2 })
    await markRead('mock-notice-booking')
    await expect(list({ unreadOnly: true })).resolves.toMatchObject({ total: 1 })
  })

  it('keeps the first read time when a notice is marked twice', async () => {
    const before = (await list()).items[2].readAt
    await markRead('mock-notice-membership')
    expect((await list()).items[2].readAt).toBe(before)
  })

  it('hides event notices without Premium, and shows them again after a renewal', async () => {
    setMockPremium(false)
    const { items, total } = await list()
    expect(items.map((item) => item.kind)).toEqual(['BOOKING', 'SUBSCRIPTION'])
    expect(total).toBe(2)
    await expect(list({ unreadOnly: true })).resolves.toMatchObject({ total: 1 })
    await expect(markRead('mock-notice-event')).rejects.toMatchObject({ status: 404, code: 'NOTIFICATION_NOT_FOUND' })
    await markRead('mock-notice-booking') // still works

    setMockPremium(true)
    const eventNotice = (await list()).items[1]
    expect(eventNotice).toMatchObject({ kind: 'EVENT', readAt: null })
  })

  it('answers 404 for an unknown notice', async () => {
    await expect(markRead('nope')).rejects.toMatchObject({ status: 404, code: 'NOTIFICATION_NOT_FOUND' })
  })

  it('answers auth with auth.ok, then sends one live notice that is also in the list', async () => {
    const [ready, live] = await sendAndReceive(AUTH, 2)
    expect(ready.type).toBe('auth.ok')
    expect(live).toMatchObject({ type: 'notification.created', notification: { kind: 'BOOKING', readAt: null } })

    const { items, total } = await list()
    expect(total).toBe(4)
    expect(items[0]).toEqual(live.notification)
  })

  it('does not add the live notice again after a reconnect', async () => {
    await sendAndReceive(AUTH, 2)
    socket.close()
    await sendAndReceive(AUTH, 1)
    await expect(list()).resolves.toMatchObject({ total: 4 })
  })

  it('closes with 4401 when the first message has no token', async () => {
    sendAndReceive(JSON.stringify({ type: 'auth' }), 1)
    const code = await new Promise((resolve) => {
      socket.onclose = (event) => resolve(event.code)
    })
    expect(code).toBe(4401)
  })
})
