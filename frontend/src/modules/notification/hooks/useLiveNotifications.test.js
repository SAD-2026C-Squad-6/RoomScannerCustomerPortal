import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { resetEventMocks, setMockPremium } from '../../../mocks/handlers/events'
import { resetNotificationMocks } from '../../../mocks/handlers/notifications'
import { server } from '../../../mocks/server'
import { httpClient } from '../../../shared/http/httpClient'
import { connectNotificationSocket } from '../../../shared/socket/socketClient'
import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { useLiveNotifications } from './useLiveNotifications'
import { useNotifications } from './useNotifications'
import { useUnreadCount } from './useUnreadCount'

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

const onSync = vi.fn() // the membership check: true when it worked
const start = () => renderHook(() => useLiveNotifications({ onSync }))

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks()
  setMockPremium(true)
  resetNotificationMocks()
  onSync.mockReset().mockResolvedValue(true)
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
    setPremium(true) // the mock inbox has an event notice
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
    setPremium(true)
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

    it('throws a held event notice away when Premium ends, also when Premium starts again before the inbox is in', async () => {
      const hook = start()
      setPremium(true)
      await connect()
      push(notice('held-event', 'EVENT'))
      push(notice('held-booking'))
      setPremium(false)
      setPremium(true)
      push(notice('new-event', 'EVENT'))
      answers[0]([])
      await waitFor(() => expect(toastIds(hook)).toEqual(['new-event', 'held-booking']))
      expect(storeIds().toSorted()).toEqual(['held-booking', 'new-event'])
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
    setPremium(true)
    start()
    act(() => document.dispatchEvent(new Event('visibilitychange')))
    await waitFor(() => expect(storeIds()).toHaveLength(3))
    expect(onSync).toHaveBeenCalledTimes(1)
  })

  // Two windows side by side: the page was visible all the time, so only the window's focus says that the customer is back.
  it('gets a missed notice when a visible window gets the focus, with one request for each thing', async () => {
    const lists = { inbox: 0, unread: 0 }
    server.use(
      http.get('*/api/notifications', ({ request }) => {
        const isForBell = new URL(request.url).searchParams.has('unreadOnly')
        lists[isForBell ? 'unread' : 'inbox'] += 1
        return HttpResponse.json({ items: isForBell ? [] : [notice('missed')], nextCursor: null, total: 1 })
      }),
    )
    start()
    renderHook(() => useUnreadCount())
    await waitFor(() => expect(lists.unread).toBe(1)) // the bell, at the start

    act(() => window.dispatchEvent(new Event('focus')))
    await waitFor(() => expect(storeIds()).toEqual(['missed']))
    await waitFor(() => expect(bellNumber()).toBe(1))
    expect(lists).toEqual({ inbox: 1, unread: 2 })
    expect(onSync).toHaveBeenCalledTimes(1)

    act(() => useAuthStore.getState().clearSession())
    act(() => document.dispatchEvent(new Event('visibilitychange')))
    act(() => window.dispatchEvent(new Event('focus')))
    await act(wait)
    expect(lists).toEqual({ inbox: 1, unread: 2 }) // signed out: nothing is asked
  })

  it.each([
    ['tab', () => document.dispatchEvent(new Event('visibilitychange'))],
    ['window', () => window.dispatchEvent(new Event('focus'))],
  ])('asks a busy service only once for a new token when the customer comes back to the %s with an expired one', async (_, comeBack) => {
    let asked = 0
    const expired = () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'Expired' }, { status: 401 })
    server.use(
      http.get('*/api/notifications', expired),
      http.get('*/api/subscriptions/me', expired),
      http.post('*/api/auth/refresh', () => {
        asked += 1
        return HttpResponse.json({ code: 'AUTH_RATE_LIMITED', message: 'Busy' }, { status: 429, headers: { 'Retry-After': '60' } })
      }),
    )
    setPremium(true)
    onSync.mockImplementation(() => httpClient.get('/subscriptions/me').then(() => true, () => false)) // like the real check
    start()
    act(comeBack)
    await vi.waitFor(() => expect(asked).toBe(1))
    await act(wait)
    act(comeBack)
    await act(wait)
    expect(asked).toBe(1)
    expect(useNotificationStore.getState().isMembershipKnown).toBe(false)
  })

  it.each([
    [429, 'AUTH_RATE_LIMITED'],
    [503, 'AUTH_DEPENDENCY_UNAVAILABLE'],
  ])('shows a waiting booking notice when the sign-in service is busy (%i), and asks it only once', async (status, code) => {
    const expired = () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'Expired' }, { status: 401 })
    let asked = 0
    let answerRefresh
    server.use(
      http.get('*/api/notifications', expired),
      http.get('*/api/subscriptions/me', expired),
      http.post('*/api/auth/refresh', async () => {
        asked += 1
        await new Promise((resolve) => (answerRefresh = resolve))
        return HttpResponse.json({ code, message: 'Busy' }, { status, headers: { 'Retry-After': '60' } })
      }),
    )
    onSync.mockImplementation(() => httpClient.get('/subscriptions/me').then(() => true, () => false)) // like the real check
    const hook = start()
    act(() => latest().onReady())
    await vi.waitFor(() => expect(answerRefresh).toBeTruthy())
    push(notice('n1'))
    expect(toastIds(hook)).toEqual([])
    answerRefresh()
    await waitFor(() => expect(toastIds(hook)).toEqual(['n1']))
    await act(wait)
    await act(wait)
    expect(asked).toBe(1)
    expect(storeIds()).toEqual(['n1'])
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

  describe('event notices', () => {
    const answerInbox = (items, total) =>
      server.use(
        http.get('*/api/notifications', ({ request }) =>
          new URL(request.url).searchParams.has('unreadOnly') && total === null
            ? HttpResponse.error()
            : HttpResponse.json({ items, nextCursor: null, total }),
        ),
      )
    // Connected, with an empty inbox and a membership check that said Premium.
    async function startWithPremium() {
      answerInbox([], 2)
      setPremium(true)
      const hook = start()
      act(() => latest().onReady())
      await act(wait)
      push(notice('booking'))
      push(notice('event', 'EVENT'))
      expect(toastIds(hook)).toEqual(['event', 'booking'])
      return hook
    }
    const comeBackToTab = async () => {
      act(() => document.dispatchEvent(new Event('visibilitychange')))
      await act(wait)
    }

    it('go away with their toasts when Premium ends, and the bell gets its number again', async () => {
      const hook = await startWithPremium()
      answerInbox([], 1)
      setPremium(false)
      expect(storeIds()).toEqual(['booking'])
      expect(toastIds(hook)).toEqual(['booking'])
      expect(bellNumber()).toBe(0) // the old number counted the events too
      await waitFor(() => expect(bellNumber()).toBe(1))
    })

    it('are not saved or shown when they arrive after Premium ended', async () => {
      const hook = await startWithPremium()
      setPremium(false)
      push(notice('late-event', 'EVENT'))
      push(notice('late-booking'))
      expect(storeIds()).toEqual(['late-booking', 'booking'])
      expect(toastIds(hook)).toEqual(['late-booking', 'booking'])
    })

    it('are not saved or shown when Premium ends while they wait for the inbox', async () => {
      const hook = await startWithPremium()
      act(() => document.dispatchEvent(new Event('visibilitychange')))
      push(notice('held-event', 'EVENT'))
      setPremium(false)
      await act(wait)
      expect(storeIds()).toEqual(['booking'])
      expect(toastIds(hook)).toEqual(['booking'])
    })

    it('go away with the old number on the bell when the membership check fails, until one works', async () => {
      const hook = await startWithPremium()
      onSync.mockResolvedValue(false)
      answerInbox([notice('event', 'EVENT'), notice('booking')], null)
      await comeBackToTab()
      push(notice('late-event', 'EVENT'))
      expect(storeIds()).toEqual(['booking'])
      expect(toastIds(hook)).toEqual(['booking'])
      expect(bellNumber()).toBe(0)

      onSync.mockResolvedValue(true)
      answerInbox([notice('event', 'EVENT'), notice('booking')], 2)
      await comeBackToTab()
      expect(storeIds().toSorted()).toEqual(['booking', 'event'])
      push(notice('new-event', 'EVENT'))
      expect(toastIds(hook)[0]).toBe('new-event')
    })

    it('stay away when the check fails on connecting and again when the inbox opens', async () => {
      answerInbox([notice('event', 'EVENT'), notice('booking')], 2)
      setPremium(true)
      onSync.mockResolvedValue(false)
      const hook = start()
      act(() => latest().onReady())
      await act(wait)
      expect(storeIds()).toEqual(['booking'])
      renderHook(() => useNotifications({ view: 'all', onSync }))
      await act(wait)
      expect(onSync).toHaveBeenCalledTimes(2)
      expect(storeIds()).toEqual(['booking'])
      expect(toastIds(hook)).toEqual([])
    })

    it('go away with their toasts when the check of the inbox fails, and new ones too', async () => {
      const hook = await startWithPremium()
      onSync.mockResolvedValue(false)
      renderHook(() => useNotifications({ view: 'all', onSync }))
      await act(wait)
      expect(toastIds(hook)).toEqual(['booking'])
      push(notice('late-event', 'EVENT'))
      expect(toastIds(hook)).toEqual(['booking'])
    })

    it('stay out of the bell when its number was asked for before the check failed', async () => {
      const page = (items, total) => HttpResponse.json({ items, nextCursor: null, total })
      let answerCount
      server.use(
        http.get('*/api/notifications', async ({ request }) => {
          if (!new URL(request.url).searchParams.has('unreadOnly')) return page([notice('event', 'EVENT'), notice('booking')], 2)
          await new Promise((resolve) => (answerCount = resolve))
          return page([], 2)
        }),
      )
      setPremium(true)
      onSync.mockResolvedValue(false)
      start()
      act(() => latest().onReady())
      await act(wait)
      expect(storeIds()).toEqual(['booking'])
      expect(bellNumber()).toBe(0)
      answerCount()
      await act(wait)
      expect(bellNumber()).toBe(0)

      answerInbox([], 1) // a number that is asked for after that counts
      push(notice('booking'))
      await waitFor(() => expect(bellNumber()).toBe(1))
    })

    it('wait for the first membership check after signing in', async () => {
      answerInbox([], 1)
      let answerCheck
      onSync.mockReturnValue(new Promise((resolve) => (answerCheck = resolve)))
      const hook = start()
      act(() => latest().onReady())
      push(notice('event', 'EVENT'))
      await act(wait)
      expect(toastIds(hook)).toEqual([])
      setPremium(true)
      await act(async () => answerCheck(true))
      expect(toastIds(hook)).toEqual(['event'])
    })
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

  // The notices are in, but wait for the membership. Premium ends and starts again meanwhile, so the event notices in them
  // are out of date.
  describe('when the membership answers after the inbox', () => {
    let checks // checks[0](true): the first membership check has worked
    beforeEach(() => {
      checks = []
      onSync.mockReset().mockImplementation(() => new Promise((resolve) => checks.push(resolve)))
      setPremium(true)
    })
    const answerInbox = (...items) =>
      server.use(http.get('*/api/notifications', () => HttpResponse.json({ items, nextCursor: null, total: 0 })))
    const answerCheck = async (number, hasWorked) => {
      await act(async () => checks[number](hasWorked))
      await act(wait)
    }
    const connect = async () => {
      act(() => latest().onReady())
      await act(wait)
    }
    const comeBackToTab = async () => {
      act(() => document.dispatchEvent(new Event('visibilitychange')))
      await act(wait)
    }
    const openInbox = async () => {
      const inbox = renderHook(() => useNotifications({ view: 'all', onSync }))
      await act(wait)
      return inbox
    }

    it('brings no old event notice back after connecting', async () => {
      const hook = start()
      answerInbox(notice('old-event', 'EVENT'), notice('booking'))
      await connect() // check 0 waits
      push(notice('live-booking'))
      const inbox = await openInbox()
      setPremium(false)
      await answerCheck(1, true)
      expect(storeIds()).toEqual(['booking'])

      answerInbox(notice('new-event', 'EVENT'), notice('booking'))
      setPremium(true)
      act(() => inbox.result.current.reload())
      await answerCheck(2, true)
      expect(storeIds().toSorted()).toEqual(['booking', 'new-event'])

      await answerCheck(0, true)
      expect(storeIds().toSorted()).toEqual(['booking', 'live-booking', 'new-event'])
      expect(toastIds(hook)).toEqual(['live-booking'])
    })

    it('brings no old event notice back in the inbox', async () => {
      start()
      answerInbox(notice('old-event', 'EVENT'), notice('booking'))
      await openInbox() // check 0 waits
      await connect()
      await answerCheck(1, false)
      expect(storeIds()).toEqual(['booking'])

      answerInbox(notice('new-event', 'EVENT'), notice('booking'))
      await comeBackToTab()
      await answerCheck(2, true)
      expect(storeIds().toSorted()).toEqual(['booking', 'new-event'])

      await answerCheck(0, true)
      expect(storeIds().toSorted()).toEqual(['booking', 'new-event'])
    })

    it('keeps an event notice that a newer answer brought back, and what was read', async () => {
      start()
      answerInbox(notice('event', 'EVENT'), notice('booking'))
      await connect()
      await answerCheck(0, true)
      await openInbox() // check 1 waits
      await comeBackToTab()
      await answerCheck(2, false)
      expect(storeIds()).toEqual(['booking'])
      await comeBackToTab()
      await answerCheck(3, true)
      act(() => useNotificationStore.getState().markRead('booking', '2026-12-28T09:00:00Z'))

      await answerCheck(1, true)
      expect(storeIds().toSorted()).toEqual(['booking', 'event'])
      const booking = useNotificationStore.getState().items.find((item) => item.notificationId === 'booking')
      expect(booking.readAt).toBe('2026-12-28T09:00:00Z')
    })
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
