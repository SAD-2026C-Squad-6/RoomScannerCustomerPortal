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
import { useReloadMembership } from '../../membership' // only in this test: the layout connects the two modules
import { notificationService } from '../services/notificationService'
import { checkMembership } from './eventAccess'
import { useLiveNotifications } from './useLiveNotifications'
import { useMarkAsRead } from './useMarkAsRead'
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
    })

    it('stay out of the bell until a check works again, also when a new booking notice comes in', async () => {
      const hook = await startWithPremium()
      onSync.mockResolvedValue(false)
      answerInbox([notice('event', 'EVENT'), notice('booking')], 3) // the backend counts the hidden event notice too
      await comeBackToTab()
      expect(bellNumber()).toBe(0)
      push(notice('booking-2'))
      await act(wait)
      expect(storeIds()).toEqual(['booking-2', 'booking'])
      expect(toastIds(hook)).toEqual(['booking-2', 'booking'])
      expect(bellNumber()).toBe(1) // only the new one, counted on this page

      onSync.mockResolvedValue(true)
      await comeBackToTab()
      expect(bellNumber()).toBe(3)
    })

    it('stay out of the bell when the next check that works says that Premium has ended', async () => {
      await startWithPremium()
      onSync.mockResolvedValue(false)
      await comeBackToTab()
      onSync.mockImplementation(async () => {
        setPremium(false)
        return true
      })
      answerInbox([notice('booking')], 1) // without Premium, the backend doesn't count event notices
      await comeBackToTab()
      expect(storeIds()).toEqual(['booking'])
      expect(bellNumber()).toBe(1)
    })

    // After a failed check the bell counts only new notices of other kinds: there is nothing to take away a second time.
    it.each([
      ['the profile page reads that Premium has ended', async () => setPremium(false)],
      ['the next check fails too', () => comeBackToTab()],
    ])('leave a newer booking on the bell after a failed check, when %s', async (_, happens) => {
      await startWithPremium()
      onSync.mockResolvedValue(false)
      await comeBackToTab()
      expect(bellNumber()).toBe(0)
      push(notice('booking-2'))
      expect(bellNumber()).toBe(1)
      await happens()
      await act(wait)
      expect(storeIds()).toEqual(['booking-2', 'booking'])
      expect(bellNumber()).toBe(1)
    })

    describe('after a failed check the bell counts by itself', () => {
      beforeEach(async () => {
        await startWithPremium() // "booking" is unread, from before the failed check
        onSync.mockResolvedValue(false)
        await comeBackToTab()
        expect(bellNumber()).toBe(0)
      })
      const markRead = async (notificationId) => {
        const { result } = renderHook(() => useMarkAsRead({ onGone: vi.fn() }))
        server.use(http.post('*/api/notifications/:id/read', () => new HttpResponse(null, { status: 204 })))
        await act(() => result.current.markAsRead(notificationId))
      }

      it.each([
        ['an older one, which it does not count', 'booking', 1],
        ['the new one', 'booking-2', 0],
      ])('and goes down only for a notice it counted, when the customer reads %s', async (_, notificationId, expected) => {
        push(notice('booking-2'))
        expect(bellNumber()).toBe(1)
        await markRead(notificationId)
        expect(bellNumber()).toBe(expected)

        onSync.mockResolvedValue(true)
        answerInbox([], 5) // the backend has the exact number again
        await comeBackToTab()
        expect(bellNumber()).toBe(5)
      })

      it('and counts a new notice that the inbox had too', async () => {
        let answer
        server.use(
          http.get('*/api/notifications', async () => {
            await new Promise((resolve) => (answer = resolve))
            return HttpResponse.json({ items: [notice('booking-2'), notice('booking')], nextCursor: null, total: 2 })
          }),
        )
        act(() => latest().onReady())
        await vi.waitFor(() => expect(answer).toBeDefined())
        push(notice('booking-2'))
        push(notice('booking-2'))
        await act(async () => answer())
        await act(wait)
        expect(storeIds().toSorted()).toEqual(['booking', 'booking-2'])
        expect(bellNumber()).toBe(1)
      })

      it('and does not count a notice from before that is sent a second time', async () => {
        push(notice('booking')) // it already gave a toast while the check still worked
        await act(wait)
        expect(storeIds()).toEqual(['booking'])
        expect(bellNumber()).toBe(0)
        push(notice('booking-2'))
        push(notice('booking-2'))
        expect(bellNumber()).toBe(1)
      })

      it('and goes down when the inbox says that a notice was read somewhere else', async () => {
        push(notice('booking-2'))
        push(notice('booking-3'))
        expect(bellNumber()).toBe(2)
        answerInbox([{ ...notice('booking-2'), readAt: '2026-12-29T09:00:00Z' }, notice('booking-3')], 1)
        await comeBackToTab()
        expect(bellNumber()).toBe(1)
      })
    })

    it('do not hold back the number on the bell before the first check has answered', async () => {
      answerInbox([], 2)
      onSync.mockReturnValue(new Promise(() => {}))
      start()
      act(() => latest().onReady())
      await waitFor(() => expect(bellNumber()).toBe(2))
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

    // With the real membership check, because that one also saves the answer for the header.
    describe('when two checks run at the same time', () => {
      let answers // answers[0]('STANDARD'), or answers[0](null) to let that check fail
      beforeEach(async () => {
        await startWithPremium()
        answers = []
        server.use(
          http.get('*/api/subscriptions/me', async () => {
            const membershipTier = await new Promise((resolve) => answers.push(resolve))
            return membershipTier ? HttpResponse.json({ membershipTier, activeTo: null }) : HttpResponse.json({}, { status: 503 })
          }),
        )
        onSync.mockImplementation(renderHook(() => useReloadMembership()).result.current)
        await comeBackToTab()
        await comeBackToTab()
        expect(answers).toHaveLength(2)
      })
      const answer = async (check, tier) => {
        answers[check](tier)
        await act(wait)
      }
      const isPremium = () => useMembershipStore.getState().isPremium

      it.each([['STANDARD', true], ['PREMIUM', false]])(
        'an older %s answer changes nothing after a newer check has failed',
        async (tier, before) => {
          await answer(1, null)
          setPremium(before)
          push(notice('booking-2'))
          const { eventsRemoved } = useNotificationStore.getState()
          await answer(0, tier)
          expect(isPremium()).toBe(before)
          expect(useNotificationStore.getState().eventsRemoved).toBe(eventsRemoved)
          expect(useNotificationStore.getState().isMembershipKnown).toBe(false)
          expect(bellNumber()).toBe(1)
        },
      )

      it.each([['fails', null], ['works', 'PREMIUM']])('the newer one still counts when the older one %s first', async (_, tier) => {
        await answer(0, tier)
        expect(isPremium()).toBe(true)
        await answer(1, 'STANDARD')
        expect(isPremium()).toBe(false)
        expect(useNotificationStore.getState().isMembershipKnown).toBe(true)
      })
    })

    describe('every 60 seconds', () => {
      // The clock runs by itself, so answers still come, and pass() moves it forward.
      beforeEach(() => vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'], shouldAdvanceTime: true }))
      afterEach(() => {
        vi.restoreAllMocks()
        vi.useRealTimers()
      })
      const pass = async (seconds) => {
        act(() => vi.advanceTimersByTime(seconds * 1000))
        await act(wait)
      }

      it('go away when Premium ends while the page stays open', async () => {
        const hook = await startWithPremium()
        onSync.mockImplementation(async () => {
          setPremium(false)
          return true
        })
        await pass(59)
        expect(storeIds()).toEqual(['event', 'booking'])
        await pass(1)
        expect(storeIds()).toEqual(['booking'])
        expect(toastIds(hook)).toEqual(['booking'])
      })

      it('go away when the check fails: then the timer pauses, until the customer comes back to the tab', async () => {
        const hook = await startWithPremium()
        onSync.mockResolvedValue(false)
        answerInbox([notice('event', 'EVENT'), notice('booking')], null)
        await pass(60)
        expect(storeIds()).toEqual(['booking'])
        expect(toastIds(hook)).toEqual(['booking'])
        expect(bellNumber()).toBe(0)
        onSync.mockClear()
        await pass(300)
        expect(onSync).not.toHaveBeenCalled()

        onSync.mockResolvedValue(true)
        await comeBackToTab()
        expect(storeIds().toSorted()).toEqual(['booking', 'event'])
        onSync.mockClear()
        await pass(60)
        expect(onSync).toHaveBeenCalledTimes(1) // the timer goes on
      })

      it('pauses while the connection waits for a new token, and hides the events until it is back', async () => {
        const hook = await startWithPremium()
        onSync.mockClear()
        answerInbox([notice('event', 'EVENT'), notice('booking')], 2)
        act(() => latest().onPause())
        await act(wait)
        expect(storeIds()).toEqual(['booking'])
        expect(toastIds(hook)).toEqual(['booking'])
        await pass(300)
        expect(onSync).not.toHaveBeenCalled()

        act(() => latest().onReady())
        await act(wait)
        expect(storeIds().toSorted()).toEqual(['booking', 'event'])
        await pass(60)
        expect(onSync).toHaveBeenCalledTimes(2) // after connecting, and by the timer
      })

      it('go away on time when Premium ends, also while the inbox is still loading', async () => {
        const hook = await startWithPremium()
        let answerInboxLate
        server.use(
          http.get('*/api/notifications', async ({ request }) => {
            if (new URL(request.url).searchParams.has('unreadOnly')) return HttpResponse.json({ items: [], nextCursor: null, total: 1 })
            await new Promise((resolve) => (answerInboxLate = resolve))
            return HttpResponse.json({ items: [notice('event', 'EVENT'), notice('booking')], nextCursor: null, total: 2 })
          }),
        )
        await comeBackToTab() // the check says Premium at once, the inbox doesn't answer
        expect(storeIds()).toEqual(['event', 'booking'])
        onSync.mockImplementation(async () => {
          setPremium(false)
          return true
        })
        await pass(60)
        expect(storeIds()).toEqual(['booking'])
        expect(toastIds(hook)).toEqual(['booking'])
        answerInboxLate()
        await act(wait)
        expect(storeIds()).toEqual(['booking'])
      })

      it('are not checked again while a check is still running, but another customer is', async () => {
        await startWithPremium()
        const answers = []
        onSync.mockReset().mockImplementation(() => new Promise((resolve) => answers.push(resolve)))
        await pass(55)
        await comeBackToTab() // this check is still running when the 60 seconds are over
        await pass(5)
        expect(onSync).toHaveBeenCalledTimes(1)
        await act(async () => answers[0](true))
        await pass(60)
        expect(onSync).toHaveBeenCalledTimes(2) // it goes on after the answer

        signIn('another-customer') // the check of the customer before is still running
        setPremium(true)
        act(() => useNotificationStore.getState().setMembershipKnown(true))
        await pass(60)
        expect(onSync).toHaveBeenCalledTimes(3)
      })

      describe('when a check gets no answer', () => {
        let answers // answers[0](true) is the late answer to the first check
        beforeEach(() => {
          answers = []
        })
        const giveNoAnswer = () =>
          onSync.mockReset().mockImplementation(() => new Promise((resolve) => answers.push(resolve)))

        it('go away after 10 seconds, and a late answer does not bring them back', async () => {
          const hook = await startWithPremium()
          giveNoAnswer()
          answerInbox([notice('event', 'EVENT'), notice('booking')], 2)
          await pass(60)
          await pass(9)
          expect(storeIds()).toEqual(['event', 'booking'])
          await pass(1)
          expect(storeIds()).toEqual(['booking'])
          expect(toastIds(hook)).toEqual(['booking'])
          expect(bellNumber()).toBe(0)

          await act(async () => answers[0](true))
          push(notice('late-event', 'EVENT'))
          expect(storeIds()).toEqual(['booking'])
          await pass(300)
          expect(onSync).toHaveBeenCalledTimes(1) // the timer pauses, as after every failed check

          onSync.mockResolvedValue(true)
          await comeBackToTab()
          expect(storeIds().toSorted()).toEqual(['booking', 'event'])
        })

        // With the real membership check, because that one also saves the answer.
        it.each(['STANDARD', 'PREMIUM'])('a late %s answer is not saved, and the bell keeps a newer booking', async (tier) => {
          await startWithPremium()
          let answer
          server.use(
            http.get('*/api/subscriptions/me', async () => {
              const membershipTier = await new Promise((resolve) => (answer = resolve))
              return HttpResponse.json({ membershipTier, activeTo: null })
            }),
          )
          onSync.mockImplementation(renderHook(() => useReloadMembership()).result.current)
          await pass(60)
          await pass(10)
          expect(bellNumber()).toBe(0)
          push(notice('new-booking'))
          expect(bellNumber()).toBe(1)

          answer(tier)
          await act(wait)
          expect(bellNumber()).toBe(1)
          expect(storeIds().toSorted()).toEqual(['booking', 'new-booking'])
          expect(useMembershipStore.getState().isPremium).toBe(true) // as before the check

          server.use(http.get('*/api/subscriptions/me', () => HttpResponse.json({ membershipTier: 'STANDARD', activeTo: null })))
          answerInbox([], 3)
          await comeBackToTab()
          expect(useMembershipStore.getState().isPremium).toBe(false)
          expect(bellNumber()).toBe(3)
        })

        it('go away on time, also when the customer keeps coming back to the tab', async () => {
          await startWithPremium()
          giveNoAnswer()
          await comeBackToTab()
          await pass(6)
          await comeBackToTab()
          await pass(4)
          expect(onSync).toHaveBeenCalledTimes(2)
          expect(storeIds()).toEqual(['booking'])
          await act(async () => answers[1](true)) // the newer check works, still in time
          push(notice('new-event', 'EVENT'))
          expect(storeIds()).toContain('new-event')
        })

        it('stay when a newer check has already worked', async () => {
          await startWithPremium()
          giveNoAnswer()
          await comeBackToTab()
          await comeBackToTab()
          await act(async () => answers[1](true))
          await pass(10)
          expect(useNotificationStore.getState().isMembershipKnown).toBe(true)
        })

        it('do not hold back a booking notice for longer than that', async () => {
          giveNoAnswer()
          answerInbox([], 0)
          const hook = start()
          act(() => latest().onReady())
          push(notice('booking'))
          await pass(9)
          expect(toastIds(hook)).toEqual([])
          await pass(1)
          expect(toastIds(hook)).toEqual(['booking'])
        })
      })

      it('are not checked by the timer when only the older of two running checks has answered', async () => {
        await startWithPremium()
        onSync.mockClear()
        const answers = []
        onSync.mockImplementation(() => new Promise((resolve) => answers.push(resolve)))
        await comeBackToTab()
        await comeBackToTab()
        await act(async () => answers[0](true))
        await pass(60)
        expect(onSync).toHaveBeenCalledTimes(2)
      })

      it.each([
        [429, 'AUTH_RATE_LIMITED'],
        [503, 'AUTH_DEPENDENCY_UNAVAILABLE'],
      ])('ask a busy sign-in service only once, also when the connection comes back after that (%i)', async (status, code) => {
        const sockets = []
        vi.stubGlobal('WebSocket', class {
          constructor() {
            sockets.push(this)
          }
          send() {}
          close() {}
        })
        connectNotificationSocket.mockImplementation(realConnect)
        answerInbox([], 0)
        setPremium(true)
        start()
        act(() => {
          sockets[0].onopen()
          sockets[0].onmessage({ data: '{"type":"auth.ok"}' })
        })
        await act(wait)

        let asked = 0
        const expired = () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'Expired' }, { status: 401 })
        server.use(
          http.get('*/api/subscriptions/me', expired),
          http.post('*/api/auth/refresh', () => {
            asked += 1
            return HttpResponse.json({ code, message: 'Busy' }, { status, headers: { 'Retry-After': '60' } })
          }),
        )
        onSync.mockImplementation(() => httpClient.get('/subscriptions/me').then(() => true, () => false)) // like the real check
        act(() => sockets[0].onclose({ code: 1006 })) // the connection drops, and comes back after about 1 second
        await pass(60)
        expect(asked).toBe(1)
        await vi.waitFor(() => expect(sockets).toHaveLength(2), { timeout: 2000 })
        act(() => {
          sockets[1].onopen()
          sockets[1].onclose({ code: 4401 })
        })
        await act(wait)
        expect(asked).toBe(1)
        vi.unstubAllGlobals()
      })

      it('checks only the membership, not the inbox', async () => {
        await startWithPremium()
        await act(wait) // the two live notices still ask for the bell's number
        const asked = vi.fn()
        server.use(http.get('*/api/notifications', asked))
        onSync.mockClear()
        await pass(60)
        await pass(60)
        expect(onSync).toHaveBeenCalledTimes(2)
        expect(asked).not.toHaveBeenCalled()
      })

      it('does not check in a hidden tab, or without Premium', async () => {
        await startWithPremium()
        onSync.mockClear()
        const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
        await pass(60)
        visibility.mockReturnValue('visible')
        setPremium(false)
        await pass(60)
        expect(onSync).not.toHaveBeenCalled()
        setPremium(true)
        await pass(60)
        expect(onSync).toHaveBeenCalledTimes(1)
      })

      it('stops after signing out', async () => {
        await startWithPremium()
        onSync.mockClear()
        act(() => useAuthStore.getState().clearSession())
        setPremium(true) // so only the stopped timer can explain that nothing is asked
        await pass(120)
        expect(onSync).not.toHaveBeenCalled()
      })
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
      await openInbox()
      setPremium(false)
      await answerCheck(1, true)
      expect(storeIds()).toEqual(['booking'])

      answerInbox(notice('new-event', 'EVENT'), notice('booking'))
      setPremium(true) // the inbox loads again by itself
      await act(wait)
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

    // An older check fails after the inbox is in, then the newer one says Premium: the page is out of date, but the event
    // notices may be shown again, so the list is asked for once more (Minh, PR #185).
    describe('and an older check fails in between', () => {
      const event = notice('event', 'EVENT')
      const booking = notice('booking')
      let pages // the pages that were asked for: the cursor of each, or null for the first page
      let isBroken
      beforeEach(() => {
        pages = []
        isBroken = false
        server.use(
          http.get('*/api/notifications', ({ request }) => {
            const { searchParams } = new URL(request.url)
            if (searchParams.has('unreadOnly')) return HttpResponse.json({ items: [], nextCursor: null, total: 1 })
            if (isBroken) return HttpResponse.error()
            pages.push(searchParams.get('cursor'))
            return HttpResponse.json({ items: [event, booking], nextCursor: null, total: 2 })
          }),
        )
        start()
      })

      it('shows the event notices in the inbox, with one more request', async () => {
        const older = checkMembership(onSync) // check 0, without a list: the 60-second timer
        const inbox = await openInbox()
        expect(pages).toHaveLength(1)
        await answerCheck(0, false)
        await older
        expect(storeIds()).toEqual([])
        await answerCheck(1, true) // the list is asked for again, with its own check
        await answerCheck(2, true)
        expect(inbox.result.current.status).toBe('success')
        expect(storeIds().toSorted()).toEqual(['booking', 'event'])
        expect(pages).toHaveLength(2)
      })

      it('shows them after connecting too, and the other notices also when the list fails then', async () => {
        checkMembership(onSync)
        await connect()
        await answerCheck(0, false)
        await answerCheck(1, true)
        expect(storeIds().toSorted()).toEqual(['booking', 'event'])
        expect(pages).toHaveLength(2)

        act(() => useNotificationStore.getState().clear())
        checkMembership(onSync)
        await comeBackToTab()
        isBroken = true
        await answerCheck(2, false)
        await answerCheck(3, true)
        expect(storeIds()).toEqual(['booking'])
      })

      it('shows none when Premium has ended, also with one more request', async () => {
        checkMembership(onSync)
        await openInbox()
        await answerCheck(0, false)
        setPremium(false)
        await answerCheck(1, true)
        await answerCheck(2, true)
        expect(storeIds()).toEqual(['booking'])
        expect(pages).toHaveLength(2)
      })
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

  // The inbox is open and loaded, the membership check fails, and a later one works. The live connection only gets the
  // newest 20 notices of All, so the open tab has to load its own list again (Minh, PR #185).
  // The same when Premium ends and starts again: then both checks work.
  describe('an open inbox tab, when the customer may see event notices again', () => {
    const PAGE = 20 // notices on one page, like the backend
    const at = (minutesAgo) => new Date(Date.now() - minutesAgo * 60_000).toISOString()
    const event = { ...notice('event', 'EVENT'), createdAt: at(1000) } // the oldest one, and the only unread one
    const readBookings = (count) =>
      Array.from({ length: count }, (_, i) => ({ ...notice(`read-${i}`), readAt: at(0), createdAt: at(i + 1) }))
    let tabRequests // how often the open tab asked for a page: not the bell, and not the live connection
    let hold // when set, the answer for the open tab waits for it

    // The timer of 60 seconds is played by pass(); answers still come by themselves.
    beforeEach(() => {
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'], shouldAdvanceTime: true })
      tabRequests = 0
      hold = null
      const { getNotifications } = notificationService
      vi.spyOn(notificationService, 'getNotifications').mockImplementation(async (filter, page) => {
        const isForTab = page !== undefined // only the tab says which page it wants
        const waitFor = hold
        if (isForTab) tabRequests += 1
        const answer = await getNotifications(filter, page)
        if (isForTab) await waitFor
        return answer
      })
    })
    afterEach(() => {
      vi.restoreAllMocks()
      vi.useRealTimers()
    })

    const answerInbox = (notices) =>
      server.use(
        http.get('*/api/notifications', ({ request }) => {
          const { searchParams } = new URL(request.url)
          const list = searchParams.has('unreadOnly') ? notices.filter((item) => item.readAt === null) : notices
          const from = Number(searchParams.get('cursor') ?? 0)
          const next = from + PAGE
          return HttpResponse.json({ items: list.slice(from, next), nextCursor: next < list.length ? String(next) : null, total: list.length })
        }),
      )
    const pass = async (seconds) => {
      act(() => vi.advanceTimersByTime(seconds * 1000))
      await act(wait)
    }
    const comeBackToTab = async () => {
      act(() => document.dispatchEvent(new Event('visibilitychange')))
      await act(wait)
    }
    const shownIds = (inbox) => inbox.result.current.notifications.map((item) => item.notificationId)
    async function openTab(view, notices) {
      answerInbox(notices)
      setPremium(true)
      start()
      const inbox = renderHook(() => useNotifications({ view, onSync }))
      act(() => latest().onReady())
      await act(wait)
      expect(inbox.result.current.status).toBe('success')
      return inbox
    }
    const failCheck = async () => {
      onSync.mockResolvedValue(false)
      await pass(60)
      expect(storeIds()).not.toContain('event')
      expect(bellNumber()).toBe(0)
      onSync.mockResolvedValue(true)
      tabRequests = 0
    }

    it.each([19, 20, 21])('shows the unread event notice again behind %i newer ones, with one more request', async (count) => {
      const inbox = await openTab('unread', [...readBookings(count), event])
      expect(shownIds(inbox)).toEqual(['event'])
      await failCheck()
      expect(shownIds(inbox)).toEqual([])

      await comeBackToTab()
      expect(shownIds(inbox)).toEqual(['event'])
      expect(bellNumber()).toBe(1)
      expect(tabRequests).toBe(1)
      await pass(60)
      await pass(60)
      expect(tabRequests).toBe(1) // the timer never asks for the list
    })

    describe('after Premium ended and started again', () => {
      // Both checks work: the first one says Standard, and the backend leaves the event notices out.
      const answerTier = (isPremium) =>
        onSync.mockImplementation(async () => {
          setPremium(isPremium)
          return true
        })
      const endPremium = async (others) => {
        answerInbox(others)
        answerTier(false)
        await pass(60)
        expect(storeIds()).not.toContain('event')
        tabRequests = 0
      }

      it.each([19, 20, 21])('shows the unread event notice again behind %i newer ones, with one more request', async (count) => {
        const others = readBookings(count)
        const inbox = await openTab('unread', [...others, event])
        await endPremium(others)
        expect(shownIds(inbox)).toEqual([])
        expect(bellNumber()).toBe(0)

        answerInbox([...others, event])
        answerTier(true)
        await comeBackToTab()
        expect(shownIds(inbox)).toEqual(['event'])
        expect(bellNumber()).toBe(1)
        expect(tabRequests).toBe(1)
        await pass(60)
        await pass(60)
        expect(tabRequests).toBe(1) // Premium goes on: the timer never asks for the list
      })

      it('shows it next to a new unread notice about the membership', async () => {
        const others = readBookings(20)
        const inbox = await openTab('unread', [...others, event])
        await endPremium(others)

        const renewed = notice('renewed', 'SUBSCRIPTION')
        answerInbox([renewed, ...others, event])
        answerTier(true)
        await comeBackToTab()
        expect(shownIds(inbox)).toEqual(['renewed', 'event'])
        expect(bellNumber()).toBe(2)
        expect(tabRequests).toBe(1)
      })

      it('shows it when Premium starts while the tab is still loading', async () => {
        const others = readBookings(20)
        const inbox = await openTab('unread', [...others, event])
        await endPremium(others)
        let letGo
        hold = new Promise((resolve) => (letGo = resolve))
        act(() => inbox.result.current.reload()) // this page is still without event notices
        await act(wait)
        expect(inbox.result.current.status).toBe('loading')

        hold = null
        answerInbox([...others, event])
        answerTier(true)
        await comeBackToTab()
        letGo()
        await act(wait)
        expect(shownIds(inbox)).toEqual(['event'])
        expect(tabRequests).toBe(2)
      })

      it('drops an older page that was on its way, and Load more brings it', async () => {
        const others = readBookings(25)
        const inbox = await openTab('all', [...others, event])
        let letGo
        hold = new Promise((resolve) => (letGo = resolve))
        act(() => { inbox.result.current.loadMore() })
        hold = null
        await act(wait) // the backend has answered with the event notice, but the answer is still on its way
        await endPremium(others)
        answerInbox([...others, event])
        answerTier(true)
        await comeBackToTab()
        letGo()
        await act(wait)
        expect(shownIds(inbox)).toHaveLength(20)
        expect(inbox.result.current.isLoadingMore).toBe(false)
        await act(() => inbox.result.current.loadMore())
        expect(shownIds(inbox)).toHaveLength(26)
        expect(shownIds(inbox)).toContain('event')
      })

      it('loads once when a check failed in between', async () => {
        const others = readBookings(20)
        const inbox = await openTab('unread', [...others, event])
        await endPremium(others)
        onSync.mockImplementation(async () => false)
        await comeBackToTab()
        expect(tabRequests).toBe(0)

        answerInbox([...others, event])
        answerTier(true)
        await comeBackToTab()
        expect(shownIds(inbox)).toEqual(['event'])
        expect(bellNumber()).toBe(1)
        expect(tabRequests).toBe(1)
      })

      it('shows it when that failed check was followed by Try again, and Premium starts while the tab is loading', async () => {
        const others = readBookings(20)
        const inbox = await openTab('unread', [...others, event])
        await endPremium(others)
        onSync.mockImplementation(async () => false)
        await comeBackToTab()

        // The list is answered before Premium starts, the membership after it.
        let answerCheck
        onSync.mockImplementation(async () => {
          await new Promise((resolve) => (answerCheck = resolve))
          setPremium(true)
          return true
        })
        act(() => inbox.result.current.reload())
        await act(wait)
        answerInbox([...others, event])
        answerTier(true)
        answerCheck()
        await act(wait)
        expect(shownIds(inbox)).toEqual(['event'])
        expect(tabRequests).toBe(2)
      })

      it('drops the late answer when another customer signs in', async () => {
        const others = readBookings(20)
        const inbox = await openTab('unread', [...others, event])
        await endPremium(others)
        let letGo
        hold = new Promise((resolve) => (letGo = resolve))
        answerInbox([...others, event])
        answerTier(true)
        await comeBackToTab()
        expect(tabRequests).toBe(1)

        hold = null
        signIn('another-token')
        answerInbox([notice('of-the-new-customer')])
        await act(wait)
        letGo()
        await act(wait)
        expect(shownIds(inbox)).toEqual(['of-the-new-customer'])
      })
    })

    it('loads only once when it is opened right after signing in', async () => {
      answerInbox([event])
      onSync.mockImplementation(async () => {
        setPremium(true)
        return true
      })
      start()
      const inbox = renderHook(() => useNotifications({ view: 'unread', onSync }))
      await act(wait)
      expect(shownIds(inbox)).toEqual(['event'])
      expect(tabRequests).toBe(1)
    })

    it('brings the event notice of an older page back with Load more', async () => {
      const inbox = await openTab('all', [...readBookings(25), event])
      await act(() => inbox.result.current.loadMore())
      expect(shownIds(inbox)).toContain('event')
      await failCheck()

      await comeBackToTab()
      expect(inbox.result.current.hasMore).toBe(true)
      await act(() => inbox.result.current.loadMore())
      expect(shownIds(inbox)).toHaveLength(26)
      expect(shownIds(inbox)).toContain('event')
    })

    it('drops an older page that was on its way, and Load more brings it', async () => {
      const inbox = await openTab('all', [...readBookings(25), event])
      let letGo
      hold = new Promise((resolve) => (letGo = resolve))
      act(() => { inbox.result.current.loadMore() })
      hold = null
      await failCheck()
      await comeBackToTab()
      letGo()
      await act(wait)
      expect(shownIds(inbox)).toHaveLength(20)
      expect(inbox.result.current.isLoadingMore).toBe(false)
      await act(() => inbox.result.current.loadMore())
      expect(shownIds(inbox)).toHaveLength(26)
      expect(shownIds(inbox)).toContain('event')
    })

    // Nobody knows what changed while the checks failed: here an old booking notice was read on another device.
    it('also loads the tab again when the check says that Premium has ended', async () => {
      const others = readBookings(20)
      const old = { ...notice('old'), createdAt: at(900) }
      const inbox = await openTab('unread', [...others, old, event])
      expect(shownIds(inbox)).toEqual(['old', 'event'])
      await failCheck()
      expect(shownIds(inbox)).toEqual(['old'])

      answerInbox([...others, { ...old, readAt: at(0) }])
      onSync.mockImplementation(async () => {
        setPremium(false)
        return true
      })
      await comeBackToTab()
      expect(shownIds(inbox)).toEqual([])
      expect(bellNumber()).toBe(0)
      expect(tabRequests).toBe(1)
      await pass(120)
      expect(tabRequests).toBe(1)
    })

    // Premium lapses while the checks fail, so the page still believes in the old Premium. The tab is opened: its list comes
    // without event notices, and then Premium starts again before its membership check is answered.
    describe('opened after a failed check, when Premium starts before its own check is answered', () => {
      async function openInTheMiddle(others) {
        answerInbox(others)
        setPremium(true)
        start()
        onSync.mockResolvedValue(false)
        act(() => latest().onReady())
        await act(wait)
        let answerCheck
        onSync.mockImplementation(() => new Promise((resolve) => (answerCheck = resolve)))
        const shownStates = [] // each state that was on screen
        const inbox = renderHook(() => {
          const tab = useNotifications({ view: 'unread', onSync })
          shownStates.push(tab.status)
          return tab
        })
        await act(wait) // the list is answered, the check isn't
        expect(tabRequests).toBe(1)
        return { inbox, shownStates, answerCheck: () => answerCheck(true) }
      }
      const finish = async (answerCheck) => {
        onSync.mockResolvedValue(true)
        answerCheck()
        await act(wait) // the list is asked for again
        await act(wait) // and answered
      }

      it.each([19, 20, 21])('shows the unread event notice behind %i newer ones', async (count) => {
        const others = readBookings(count)
        const { inbox, answerCheck } = await openInTheMiddle(others)
        answerInbox([...others, event])
        await finish(answerCheck)
        expect(shownIds(inbox)).toEqual(['event'])
        expect(bellNumber()).toBe(1)
        expect(tabRequests).toBe(2)
        await pass(60)
        await pass(60)
        expect(tabRequests).toBe(2) // it doesn't go on loading
      })

      it('shows it next to the live notice about the membership', async () => {
        const others = readBookings(20)
        const { inbox, answerCheck } = await openInTheMiddle(others)
        const renewed = notice('renewed', 'SUBSCRIPTION')
        answerInbox([renewed, ...others, event])
        push(renewed)
        await finish(answerCheck)
        expect(shownIds(inbox)).toEqual(['renewed', 'event'])
        expect(bellNumber()).toBe(2)
      })

      it('never shows the old empty list in between', async () => {
        const others = readBookings(20)
        const { inbox, shownStates, answerCheck } = await openInTheMiddle(others)
        answerInbox([...others, event])
        let letGo
        hold = new Promise((resolve) => (letGo = resolve))
        await finish(answerCheck)
        expect(new Set(shownStates)).toEqual(new Set(['loading']))
        letGo()
        await act(wait)
        expect(shownIds(inbox)).toEqual(['event'])
      })
    })

    it('starts again when a check fails and works while the tab is still loading', async () => {
      const inbox = await openTab('unread', [...readBookings(20), event])
      await failCheck()
      let letGo
      hold = new Promise((resolve) => (letGo = resolve))
      await comeBackToTab()
      expect(inbox.result.current.status).toBe('loading')
      onSync.mockResolvedValue(false)
      await comeBackToTab()
      onSync.mockResolvedValue(true)
      await comeBackToTab()
      expect(tabRequests).toBe(2) // the first page is out of date, so it was asked for once more
      expect(inbox.result.current.status).toBe('loading')

      hold = null
      letGo()
      await act(wait)
      expect(shownIds(inbox)).toEqual(['event'])
      expect(tabRequests).toBe(2)
    })

    it('drops its late answer when another customer signs in', async () => {
      const inbox = await openTab('unread', [...readBookings(20), event])
      await failCheck()
      let letGo
      hold = new Promise((resolve) => (letGo = resolve))
      await comeBackToTab()
      expect(tabRequests).toBe(1)

      hold = null
      signIn('another-token')
      setPremium(true)
      answerInbox([notice('of-the-new-customer')])
      await act(wait)
      letGo()
      await act(wait)
      expect(shownIds(inbox)).toEqual(['of-the-new-customer'])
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
