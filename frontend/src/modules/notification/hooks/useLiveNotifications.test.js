import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { resetEventMocks, setMockPremium } from '../../../mocks/handlers/events'
import { resetNotificationMocks } from '../../../mocks/handlers/notifications'
import { server } from '../../../mocks/server'
import { connectNotificationSocket } from '../../../shared/socket/socketClient'
import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { useLiveNotifications } from './useLiveNotifications'

// Most tests play the connection themselves; the first one uses the real one, with the mock socket.
vi.mock('../../../shared/socket/socketClient', () => ({ connectNotificationSocket: vi.fn() }))
const { connectNotificationSocket: realConnect } = await vi.importActual('../../../shared/socket/socketClient')

const wait = () => new Promise((resolve) => setTimeout(resolve, 50)) // time for an answer to reach the hook
const signIn = (accessToken = 'mock-access-token', role = 'CUSTOMER') =>
  act(() => useAuthStore.getState().setSession({ accessToken, role }))
const setPremium = (isPremium) => act(() => useMembershipStore.getState().setMembership({ isPremium }))
const storeIds = () => useNotificationStore.getState().items.map((notice) => notice.notificationId)
const bellNumber = () => useNotificationStore.getState().unreadCount
const toastIds = (hook) => hook.result.current.toasts.map((notice) => notice.notificationId)
const notice = (notificationId, kind = 'BOOKING') => ({ notificationId, kind, readAt: null, createdAt: new Date().toISOString() })

let connections = [] // { onReady, onNotification, close }
const latest = () => connections.at(-1)
const push = (notification) => act(() => latest().onNotification(notification))

const onSync = vi.fn()
const start = () => renderHook(() => useLiveNotifications({ onSync }))

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks()
  setMockPremium(true)
  resetNotificationMocks()
  onSync.mockReset()
  connections = []
  connectNotificationSocket.mockReset().mockImplementation((callbacks) => {
    const connection = { ...callbacks, close: vi.fn() }
    connections.push(connection)
    return connection.close
  })
  signIn()
})
afterEach(() => {
  cleanup()
  act(() => useAuthStore.getState().clearSession())
})

describe('useLiveNotifications', () => {
  it('goes from the socket to the store, the bell and a toast', async () => {
    connectNotificationSocket.mockImplementation(realConnect)
    const hook = start()
    await waitFor(() => expect(toastIds(hook)).toEqual(['mock-notice-live']))
    await waitFor(() => expect(storeIds()).toHaveLength(4))
    expect(storeIds()[0]).toBe('mock-notice-live')
    await waitFor(() => expect(bellNumber()).toBe(3))
  })

  it('connects only for a signed-in customer', () => {
    act(() => useAuthStore.getState().clearSession())
    start()
    signIn('admin-token', 'ADMIN')
    expect(connections).toHaveLength(0)
    signIn()
    expect(connections).toHaveLength(1)
  })

  it('loads what was missed after connecting, without a toast', async () => {
    const hook = start()
    act(() => latest().onReady())
    await waitFor(() => expect(storeIds()).toHaveLength(3))
    await waitFor(() => expect(bellNumber()).toBe(2))
    expect(onSync).toHaveBeenCalledTimes(1)
    expect(toastIds(hook)).toEqual([])
  })

  describe('while the inbox is loading', () => {
    // Each inbox answer waits until the test lets it go: answers[0]([...notices]) or answers[0](null) to let it fail.
    let answers
    beforeEach(() => {
      answers = []
      server.use(
        http.get('*/api/notifications', async ({ request }) => {
          if (new URL(request.url).searchParams.has('unreadOnly')) return HttpResponse.json({ items: [], nextCursor: null, total: 1 })
          const items = await new Promise((resolve) => answers.push(resolve))
          return items ? HttpResponse.json({ items, nextCursor: null, total: items.length }) : HttpResponse.error()
        }),
      )
    })
    const connect = async () => {
      act(() => latest().onReady())
      await vi.waitFor(() => expect(answers).toHaveLength(connections.length))
    }

    it('holds a live notice back, then shows it once, also when the inbox has it too', async () => {
      const hook = start()
      await connect()
      push(notice('n1'))
      push(notice('n1'))
      expect(toastIds(hook)).toEqual([])
      expect(storeIds()).toEqual([])
      answers[0]([notice('n1'), notice('missed')])
      await waitFor(() => expect(toastIds(hook)).toEqual(['n1']))
      expect(storeIds().toSorted()).toEqual(['missed', 'n1'])
      push(notice('n2')) // the inbox is in: no waiting any more
      expect(toastIds(hook)).toEqual(['n2', 'n1'])
    })

    it('keeps a held notice read when the inbox says it was read', async () => {
      const hook = start()
      await connect()
      push(notice('n1'))
      answers[0]([{ ...notice('n1'), readAt: '2026-12-12T09:00:00Z' }])
      await waitFor(() => expect(toastIds(hook)).toEqual(['n1']))
      expect(useNotificationStore.getState().items[0].readAt).toBe('2026-12-12T09:00:00Z')
    })

    it('still shows the held notices when the inbox cannot be loaded', async () => {
      const hook = start()
      await connect()
      push(notice('n1'))
      answers[0](null)
      await waitFor(() => expect(toastIds(hook)).toEqual(['n1']))
      expect(storeIds()).toEqual(['n1'])
    })

    it('waits for the newest inbox when it is asked twice', async () => {
      const hook = start()
      await connect()
      push(notice('n1'))
      act(() => document.dispatchEvent(new Event('visibilitychange')))
      await vi.waitFor(() => expect(answers).toHaveLength(2))
      answers[0]([notice('older')])
      await act(wait)
      expect(toastIds(hook)).toEqual([])
      expect(storeIds()).toEqual([])
      answers[1]([notice('newer')])
      await waitFor(() => expect(toastIds(hook)).toEqual(['n1']))
      expect(storeIds().toSorted()).toEqual(['n1', 'newer'])
    })

    it('drops the held notices when another customer signs in', async () => {
      const hook = start()
      await connect()
      push(notice('n1'))
      signIn('another-customer')
      answers[0]([notice('late')])
      await act(wait)
      expect(toastIds(hook)).toEqual([])
      expect(storeIds()).toEqual([])
    })
  })

  it('drops a live notice of the customer before, also before the old connection is closed', () => {
    const hook = start()
    act(() => {
      useAuthStore.getState().setSession({ accessToken: 'another-customer', role: 'CUSTOMER' })
      connections[0].onNotification(notice('n1'))
    })
    expect(storeIds()).toEqual([])
    expect(toastIds(hook)).toEqual([])
  })

  it('loads again when the customer comes back to the tab', async () => {
    start()
    act(() => document.dispatchEvent(new Event('visibilitychange')))
    await waitFor(() => expect(storeIds()).toHaveLength(3))
    expect(onSync).toHaveBeenCalledTimes(1)
  })

  it('still shows a toast when the list already had the notice, but only one for each notice', async () => {
    const hook = start()
    useNotificationStore.getState().merge([notice('n1')])
    push(notice('n1'))
    push(notice('n1'))
    expect(toastIds(hook)).toEqual(['n1'])
    expect(storeIds()).toEqual(['n1'])
  })

  it('shows at most 3 toasts, newest first, and closes one', () => {
    const hook = start()
    for (const id of ['n1', 'n2', 'n3', 'n4']) push(notice(id))
    expect(toastIds(hook)).toEqual(['n4', 'n3', 'n2'])
    act(() => hook.result.current.closeToast('n3'))
    expect(toastIds(hook)).toEqual(['n4', 'n2'])
    expect(storeIds()).toHaveLength(4) // closing a toast changes nothing in the inbox
    expect(useNotificationStore.getState().items.every((item) => item.readAt === null)).toBe(true)
  })

  it('takes away event notices and event toasts when Premium ends', async () => {
    const hook = start()
    setPremium(true)
    push(notice('booking'))
    push(notice('event', 'EVENT'))
    setMockPremium(false)
    setPremium(false)
    expect(storeIds()).toEqual(['booking'])
    expect(toastIds(hook)).toEqual(['booking'])
    await waitFor(() => expect(bellNumber()).toBe(1)) // the mock's own booking notice
  })

  it('does not bring event notices back with an answer from before Premium ended', async () => {
    let answer
    server.use(
      http.get('*/api/notifications', async ({ request }) => {
        if (new URL(request.url).searchParams.has('unreadOnly')) return HttpResponse.json({ items: [], nextCursor: null, total: 1 })
        await new Promise((resolve) => (answer = resolve))
        return HttpResponse.json({ items: [notice('event', 'EVENT'), notice('booking')], nextCursor: null, total: 2 })
      }),
    )
    start()
    setPremium(true)
    act(() => document.dispatchEvent(new Event('visibilitychange')))
    await vi.waitFor(() => expect(answer).toBeTruthy())
    setPremium(false)
    answer()
    await waitFor(() => expect(storeIds()).toEqual(['booking']))
  })

  it('closes on sign out, empties the toasts, and drops a late answer', async () => {
    let answer
    server.use(
      http.get('*/api/notifications', async () => {
        await new Promise((resolve) => (answer = resolve))
        return HttpResponse.json({ items: [notice('late')], nextCursor: null, total: 1 })
      }),
    )
    const hook = start()
    push(notice('n1'))
    act(() => document.dispatchEvent(new Event('visibilitychange')))
    await vi.waitFor(() => expect(answer).toBeTruthy())
    act(() => useAuthStore.getState().clearSession())
    expect(latest().close).toHaveBeenCalledTimes(1)
    expect(toastIds(hook)).toEqual([])
    answer()
    await act(wait)
    expect(storeIds()).toEqual([])
  })

  it('opens a new connection for another account', () => {
    const hook = start()
    push(notice('n1'))
    signIn('another-customer')
    expect(connections[0].close).toHaveBeenCalledTimes(1)
    expect(connections).toHaveLength(2)
    expect(toastIds(hook)).toEqual([])
  })
})
