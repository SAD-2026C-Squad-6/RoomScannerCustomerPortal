import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../http/ApiError'
import { refreshOnce } from '../http/session'
import { useAuthStore } from '../state/authStore'
import { connectNotificationSocket } from './socketClient'

vi.mock('../http/session', () => ({ refreshOnce: vi.fn() }))

// A WebSocket without a network: the test plays the server.
let sockets = []
class FakeWebSocket {
  constructor(url) {
    this.url = url
    this.sent = []
    this.isClosed = false
    sockets.push(this)
  }
  send(text) {
    this.sent.push(JSON.parse(text))
  }
  close() {
    this.isClosed = true
  }
  receive(message) {
    this.onmessage({ data: typeof message === 'string' ? message : JSON.stringify(message) })
  }
  accept() {
    this.onopen()
    this.receive({ type: 'auth.ok', expiresAt: '2027-01-01T10:15:00Z' })
  }
}
const latest = () => sockets.at(-1)
const seconds = (count) => vi.advanceTimersByTimeAsync(count * 1000)
const signIn = () => useAuthStore.getState().setSession({ accessToken: 'token-1', role: 'CUSTOMER' })
const setToken = (accessToken) => useAuthStore.setState({ accessToken })

let onReady
let onNotification
let onPause
let close

beforeEach(() => {
  vi.useFakeTimers()
  vi.stubGlobal('WebSocket', FakeWebSocket)
  vi.spyOn(Math, 'random').mockReturnValue(1) // the full waiting time
  refreshOnce.mockReset().mockImplementation(async () => setToken('token-2'))
  sockets = []
  signIn()
  onReady = vi.fn()
  onNotification = vi.fn()
  onPause = vi.fn()
  close = connectNotificationSocket({ onReady, onNotification, onPause })
})
afterEach(() => {
  close()
  useAuthStore.getState().clearSession()
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('socketClient, connected', () => {
  it('sends the token as the first message, not in the URL', () => {
    latest().onopen()
    expect(latest().url).toMatch(/^ws:.*\/ws\/notifications$/)
    expect(latest().sent).toEqual([{ type: 'auth', accessToken: 'token-1' }])
  })

  it('is ready only after auth.ok', () => {
    latest().onopen()
    expect(onReady).not.toHaveBeenCalled()
    latest().receive({ type: 'auth.ok' })
    expect(onReady).toHaveBeenCalledTimes(1)
  })

  it('gives a new notice to the caller and ignores messages it does not know', () => {
    latest().accept()
    latest().receive('not json')
    latest().receive('null')
    latest().receive({ type: 'something.new' })
    latest().receive({ type: 'notification.created', notification: { notificationId: 'n1' } })
    expect(onNotification.mock.calls).toEqual([[{ notificationId: 'n1' }]])
  })

  it('answers each ping with one pong', () => {
    latest().accept()
    latest().receive({ type: 'ping' })
    expect(latest().sent.slice(1)).toEqual([{ type: 'pong' }])
  })
})

describe('socketClient, connection lost', () => {
  it.each([1000, 1001, 1006, 1011, 4408, 4410, 4429])('connects again after code %i, with the same token', async (code) => {
    latest().accept()
    latest().onclose({ code })
    await seconds(0.9)
    expect(sockets).toHaveLength(1)
    await seconds(0.1)
    expect(sockets).toHaveLength(2)
    latest().accept()
    expect(onReady).toHaveBeenCalledTimes(2)
    expect(refreshOnce).not.toHaveBeenCalled()
  })

  it('waits longer each time, up to 30 seconds', async () => {
    for (const wait of [1, 2, 4, 8, 16, 30, 30]) {
      const before = sockets.length
      latest().onclose({ code: 1006 })
      await seconds(wait - 0.1)
      expect(sockets).toHaveLength(before)
      await seconds(0.1)
      expect(sockets).toHaveLength(before + 1)
    }
  })

  it('starts at 1 second again only after a connection that lived 60 seconds', async () => {
    latest().onclose({ code: 1006 })
    await seconds(1)
    latest().accept()
    latest().onclose({ code: 1006 }) // too short: the next wait is 2 seconds
    await seconds(1)
    expect(sockets).toHaveLength(2)
    await seconds(1)
    expect(sockets).toHaveLength(3)
    latest().accept()
    await seconds(60)
    latest().onclose({ code: 1006 })
    await seconds(1)
    expect(sockets).toHaveLength(4)
  })

  it('waits without internet, and connects again as soon as it is back', async () => {
    const onLine = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    latest().onclose({ code: 1006 })
    await seconds(120)
    expect(sockets).toHaveLength(1)
    onLine.mockReturnValue(true)
    window.dispatchEvent(new Event('online'))
    expect(sockets).toHaveLength(2)
    window.dispatchEvent(new Event('online'))
    expect(sockets).toHaveLength(2)
  })

  it.each([4403, 1008, 1009])('stops after code %i', async (code) => {
    latest().accept()
    latest().onclose({ code })
    await seconds(60)
    expect(sockets).toHaveLength(1)
  })
})

describe('socketClient, token not valid (4401)', () => {
  const expire = async () => {
    latest().onclose({ code: 4401 })
    await seconds(0)
  }

  it('gets a new token and connects again at once', async () => {
    latest().accept()
    await expire()
    expect(refreshOnce).toHaveBeenCalledTimes(1)
    latest().onopen()
    expect(sockets).toHaveLength(2)
    expect(latest().sent).toEqual([{ type: 'auth', accessToken: 'token-2' }])
    expect(onPause).not.toHaveBeenCalled()
  })

  it('uses the token that another request has already renewed', async () => {
    latest().accept()
    setToken('token-from-another-request')
    await expire()
    latest().onopen()
    expect(refreshOnce).not.toHaveBeenCalled()
    expect(latest().sent[0].accessToken).toBe('token-from-another-request')
  })

  it('stops when the new token is refused too', async () => {
    latest().accept()
    await expire()
    latest().onopen()
    await expire()
    await seconds(60)
    expect(refreshOnce).toHaveBeenCalledTimes(1)
    expect(sockets).toHaveLength(2)
  })

  it('may renew the token again after a connection that lived 60 seconds', async () => {
    latest().accept()
    await expire()
    latest().accept()
    await seconds(60)
    await expire()
    expect(refreshOnce).toHaveBeenCalledTimes(2)
    expect(sockets).toHaveLength(3)
  })

  describe.each([
    [429, 'AUTH_RATE_LIMITED'],
    [503, 'AUTH_DEPENDENCY_UNAVAILABLE'],
  ])('when the service for a new token is busy (%i)', (status, code) => {
    beforeEach(async () => {
      refreshOnce.mockRejectedValue(new ApiError({ status, code, message: 'busy' }))
      latest().accept()
      await expire()
    })

    it('waits, and never asks again by itself', async () => {
      await seconds(300)
      window.dispatchEvent(new Event('online'))
      expect(refreshOnce).toHaveBeenCalledTimes(1)
      expect(sockets).toHaveLength(1)
      expect(onPause).toHaveBeenCalledTimes(1)
    })

    it('connects again once when another request has got a new token', async () => {
      setToken('token-from-another-request')
      expect(sockets).toHaveLength(2)
      latest().accept()
      expect(latest().sent[0].accessToken).toBe('token-from-another-request')
      expect(onReady).toHaveBeenCalledTimes(2)
      setToken('an-even-newer-token')
      expect(sockets).toHaveLength(2)
      expect(refreshOnce).toHaveBeenCalledTimes(1)
    })

    it('does nothing with a new token after it was closed', () => {
      close()
      setToken('token-from-another-request')
      expect(sockets).toHaveLength(1)
    })

    it('does nothing with the token of another account, or during sign out', () => {
      useAuthStore.getState().setSignOut('working')
      setToken('token-from-sign-out')
      expect(sockets).toHaveLength(1)
      useAuthStore.getState().setSession({ accessToken: 'another-account', role: 'CUSTOMER' })
      expect(sockets).toHaveLength(1) // the caller opens a new connection for it
    })
  })

  it('never asks for a new token during sign out', async () => {
    latest().accept()
    useAuthStore.getState().setSignOut('working')
    await expire()
    await seconds(60)
    expect(refreshOnce).not.toHaveBeenCalled()
    expect(sockets).toHaveLength(1)
  })
})

describe('socketClient, closed by us', () => {
  it('closes the socket, and later messages change nothing', async () => {
    latest().accept()
    close()
    expect(latest().isClosed).toBe(true)
    latest().receive({ type: 'notification.created', notification: { notificationId: 'n1' } })
    latest().onclose({ code: 1000 })
    await seconds(60)
    expect(onNotification).not.toHaveBeenCalled()
    expect(sockets).toHaveLength(1)
  })

  it('does not connect again while it waits, or while a new token is on its way', async () => {
    latest().onclose({ code: 1006 })
    close()
    await seconds(60)
    window.dispatchEvent(new Event('online'))
    expect(sockets).toHaveLength(1)

    let finish
    refreshOnce.mockReturnValue(new Promise((resolve) => (finish = resolve)))
    close = connectNotificationSocket({ onReady, onNotification, onPause })
    latest().accept()
    latest().onclose({ code: 4401 })
    close()
    finish()
    await seconds(60)
    expect(sockets).toHaveLength(2)
  })
})
