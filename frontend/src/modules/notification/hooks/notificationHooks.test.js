import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { resetEventMocks, setMockPremium } from '../../../mocks/handlers/events'
import { resetNotificationMocks } from '../../../mocks/handlers/notifications'
import { server } from '../../../mocks/server'
import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { refreshUnreadCount } from './refreshUnreadCount'
import { useMarkAsRead } from './useMarkAsRead'
import { useNotifications } from './useNotifications'
import { useUnreadCount } from './useUnreadCount'

// The mocks start with a booking and an event notice (unread) and a membership notice (read).
const BOOKING = 'mock-notice-booking'
const EVENT = 'mock-notice-event'
const MEMBERSHIP = 'mock-notice-membership'

const ids = (hook) => hook.result.current.notifications.map((notice) => notice.notificationId)
const bellNumber = () => useNotificationStore.getState().unreadCount
const wait = () => new Promise((resolve) => setTimeout(resolve, 50)) // time for an answer to reach the hook
const signIn = (accessToken) => useAuthStore.getState().setSession({ accessToken, role: 'CUSTOMER' })

const setPremium = (isPremium) => useMembershipStore.getState().setMembership({ isPremium })

const onSync = vi.fn() // the membership check: true when it worked

// An answer that waits until the test lets it go.
function gate() {
  let open
  const opened = new Promise((resolve) => {
    open = resolve
  })
  return { open, opened }
}

async function openInbox(view = 'all') {
  const hook = renderHook((props) => useNotifications({ ...props, onSync }), { initialProps: { view } })
  await waitFor(() => expect(hook.result.current.status).not.toBe('loading'))
  return hook
}

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks()
  setMockPremium(true) // without Premium there is no event notice
  resetNotificationMocks()
  signIn('mock-access-token')
  setPremium(true)
  onSync.mockReset().mockResolvedValue(true)
})
afterEach(() => {
  cleanup()
  act(() => useAuthStore.getState().clearSession())
})

describe('useNotifications', () => {
  it('loads all notices or only the unread ones, and the number on the bell', async () => {
    const hook = await openInbox()
    expect(ids(hook)).toEqual([BOOKING, EVENT, MEMBERSHIP])
    await waitFor(() => expect(bellNumber()).toBe(2))
    hook.rerender({ view: 'unread' })
    await waitFor(() => expect(hook.result.current.status).toBe('success'))
    expect(ids(hook)).toEqual([BOOKING, EVENT])
  })

  it('adds the next page, and keeps the notices when that page fails', async () => {
    let isDown = true
    const notice = (notificationId, hour) => ({ notificationId, readAt: null, createdAt: `2026-12-12T${hour}:00:00Z` })
    server.use(
      http.get('*/api/notifications', ({ request }) => {
        const params = new URL(request.url).searchParams
        if (params.has('unreadOnly')) return HttpResponse.json({ items: [], nextCursor: null, total: 2 })
        if (!params.has('cursor')) return HttpResponse.json({ items: [notice('n1', 12)], nextCursor: 'page-2', total: 2 })
        if (isDown) return HttpResponse.error()
        return HttpResponse.json({ items: [notice('n2', 11)], nextCursor: null, total: 2 })
      }),
    )
    const hook = await openInbox()
    await act(() => hook.result.current.loadMore())
    expect(ids(hook)).toEqual(['n1'])
    expect(hook.result.current).toMatchObject({ status: 'success', hasMore: true })
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')

    isDown = false
    await act(() => hook.result.current.loadMore())
    expect(ids(hook)).toEqual(['n1', 'n2'])
    expect(hook.result.current).toMatchObject({ hasMore: false, errorMessage: null })
    expect(bellNumber()).toBe(2) // another page does not change the number on the bell
  })

  it('reports an error, and loads again with reload', async () => {
    server.use(http.get('*/api/notifications', () => HttpResponse.error()))
    const hook = await openInbox()
    expect(hook.result.current.status).toBe('error')
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')
    server.resetHandlers()
    act(() => hook.result.current.reload())
    await waitFor(() => expect(ids(hook)).toHaveLength(3))
    expect(hook.result.current).toMatchObject({ status: 'success', errorMessage: null })
  })

  it('keeps a live notice that arrives while the list is loading, but not a notice from before', async () => {
    const answer = gate()
    server.use(
      http.get('*/api/notifications', async () => {
        await answer.opened
        return HttpResponse.json({ items: [{ notificationId: 'n1', readAt: null }], nextCursor: null, total: 1 })
      }),
    )
    useNotificationStore.getState().replaceAll([{ notificationId: 'gone', readAt: null }], 1)
    const hook = renderHook(() => useNotifications({ view: 'all', onSync }))
    act(() => useNotificationStore.getState().addPushed({ notificationId: 'live', readAt: null }))
    answer.open()
    await waitFor(() => expect(hook.result.current.status).toBe('success'))
    expect(ids(hook).toSorted()).toEqual(['live', 'n1'])
  })

  it('keeps a notice read when it was marked while an older answer was on its way', async () => {
    const hook = await openInbox()
    const older = gate()
    server.use(
      http.get('*/api/notifications', async () => {
        await older.opened
        return HttpResponse.json({ items: [{ notificationId: BOOKING, readAt: null }], nextCursor: null, total: 1 })
      }),
    )
    act(() => hook.result.current.reload())
    act(() => useNotificationStore.getState().markRead(BOOKING, '2026-12-12T09:00:00Z'))
    older.open()
    await waitFor(() => expect(hook.result.current.status).toBe('success'))
    expect(hook.result.current.notifications).toEqual([{ notificationId: BOOKING, readAt: '2026-12-12T09:00:00Z' }])
  })

  it('drops a late answer for the other view', async () => {
    const all = gate()
    let allAnswered = false
    server.use(
      http.get('*/api/notifications', async ({ request }) => {
        if (new URL(request.url).searchParams.has('unreadOnly')) {
          return HttpResponse.json({ items: [{ notificationId: 'unread', readAt: null }], nextCursor: null, total: 1 })
        }
        await all.opened
        allAnswered = true
        return HttpResponse.json({ items: [{ notificationId: 'late', readAt: null }], nextCursor: null, total: 1 })
      }),
    )
    const hook = renderHook((props) => useNotifications({ ...props, onSync }), { initialProps: { view: 'all' } })
    hook.rerender({ view: 'unread' })
    await waitFor(() => expect(ids(hook)).toEqual(['unread']))
    await act(async () => {
      all.open()
      await vi.waitFor(() => expect(allAnswered).toBe(true))
      await wait()
    })
    expect(ids(hook)).toEqual(['unread'])
  })

  // Answers per customer: the first page of A, or A's second page, waits until the test lets it go.
  function twoCustomers({ heldCursor }) {
    const held = gate()
    const asked = [] // e.g. 'A first', 'B a-page-2'
    let isReleased = false
    server.use(
      http.get('*/api/notifications', async ({ request }) => {
        const params = new URL(request.url).searchParams
        if (params.has('unreadOnly')) return HttpResponse.json({ items: [], nextCursor: null, total: 1 })
        const customer = request.headers.get('Authorization') === 'Bearer A' ? 'A' : 'B'
        const cursor = params.get('cursor')
        asked.push(`${customer} ${cursor ?? 'first'}`)
        if (customer === 'A' && cursor === heldCursor) {
          await held.opened
          isReleased = true
        }
        const page = cursor === null ? 1 : 2
        return HttpResponse.json({
          items: [{ notificationId: `${customer}${page}`, readAt: null }],
          nextCursor: page === 1 ? `${customer}-page-2` : null,
          total: 2,
        })
      }),
    )
    const release = () =>
      act(async () => {
        held.open()
        await vi.waitFor(() => expect(isReleased).toBe(true))
        await wait()
      })
    return { asked, release }
  }

  it("never shows a late first page of the customer before, and loads the new customer's list", async () => {
    const { asked, release } = twoCustomers({ heldCursor: null })
    signIn('A')
    const hook = renderHook(() => useNotifications({ view: 'all', onSync }))
    await waitFor(() => expect(asked).toEqual(['A first']))
    act(() => signIn('B'))
    await waitFor(() => expect(ids(hook)).toEqual(['B1']))
    await release()
    expect(ids(hook)).toEqual(['B1'])
    await act(() => hook.result.current.loadMore())
    expect(asked.at(-1)).toBe('B B-page-2')
  })

  it("never shows a late older page of the customer before, and starts again from the new customer's first page", async () => {
    const { asked, release } = twoCustomers({ heldCursor: 'A-page-2' })
    signIn('A')
    const hook = await openInbox()
    act(() => {
      hook.result.current.loadMore()
    })
    await waitFor(() => expect(asked).toEqual(['A first', 'A A-page-2']))
    act(() => signIn('B'))
    await waitFor(() => expect(ids(hook)).toEqual(['B1']))
    expect(hook.result.current).toMatchObject({ hasMore: true, isLoadingMore: false })
    await release()
    expect(ids(hook)).toEqual(['B1'])
  })

  it('drops a late answer also before React has started the new list', async () => {
    const { asked } = twoCustomers({ heldCursor: 'nothing' })
    signIn('A')
    const hook = await openInbox()
    const loadMoreOfA = hook.result.current.loadMore
    await act(async () => {
      signIn('B')
      await loadMoreOfA() // the button of A's list, pressed in the same moment
    })
    expect(asked).not.toContain('B A-page-2')
    await waitFor(() => expect(ids(hook)).toEqual(['B1']))
  })
})

describe('useNotifications, membership check', () => {
  it('checks each time the first page is loaded, but not for older pages', async () => {
    server.use(
      http.get('*/api/notifications', ({ request }) => {
        const isFirst = !new URL(request.url).searchParams.has('cursor')
        return HttpResponse.json({ items: [], nextCursor: isFirst ? 'page-2' : null, total: 0 })
      }),
    )
    const hook = await openInbox()
    expect(onSync).toHaveBeenCalledTimes(1)
    await act(() => hook.result.current.loadMore())
    expect(onSync).toHaveBeenCalledTimes(1)
    act(() => hook.result.current.reload())
    expect(onSync).toHaveBeenCalledTimes(2)
    hook.rerender({ view: 'unread' })
    expect(onSync).toHaveBeenCalledTimes(3)
    await waitFor(() => expect(hook.result.current.status).toBe('success'))
  })

  it('shows the other notices when the check fails, and event notices after one that works', async () => {
    onSync.mockResolvedValue(false)
    const hook = await openInbox()
    expect(hook.result.current.status).toBe('success')
    expect(ids(hook)).toEqual([BOOKING, MEMBERSHIP])
    onSync.mockResolvedValue(true)
    act(() => hook.result.current.reload())
    await waitFor(() => expect(ids(hook)).toEqual([BOOKING, EVENT, MEMBERSHIP]))
  })

  it('takes event notices away that were already there, also when the list cannot be loaded', async () => {
    const hook = await openInbox()
    expect(ids(hook)).toContain(EVENT)
    onSync.mockResolvedValue(false)
    server.use(http.get('*/api/notifications', () => HttpResponse.error()))
    act(() => hook.result.current.reload())
    await waitFor(() => expect(hook.result.current.status).toBe('error'))
    await waitFor(() => expect(ids(hook)).toEqual([BOOKING, MEMBERSHIP]))
  })

  it('brings no event notices with an older page after a failed check', async () => {
    onSync.mockResolvedValue(false)
    server.use(
      http.get('*/api/notifications', ({ request }) => {
        if (!new URL(request.url).searchParams.has('cursor')) return HttpResponse.json({ items: [], nextCursor: 'page-2', total: 0 })
        const items = [{ notificationId: 'old-event', kind: 'EVENT', readAt: null }, { notificationId: 'old-booking', kind: 'BOOKING', readAt: null }]
        return HttpResponse.json({ items, nextCursor: null, total: 0 })
      }),
    )
    const hook = await openInbox()
    await act(() => hook.result.current.loadMore())
    expect(ids(hook)).toEqual(['old-booking'])
  })

  it('uses only the newest check when an older one answers later', async () => {
    let failOlder
    onSync.mockReturnValueOnce(new Promise((resolve) => (failOlder = () => resolve(false))))
    const hook = renderHook(() => useNotifications({ view: 'all', onSync }))
    act(() => hook.result.current.reload())
    await waitFor(() => expect(ids(hook)).toContain(EVENT))
    await act(async () => failOlder())
    await act(wait)
    expect(ids(hook)).toContain(EVENT)
  })
})

describe('useMarkAsRead', () => {
  function openButton() {
    const onGone = vi.fn()
    return { onGone, hook: renderHook(() => useMarkAsRead({ onGone })) }
  }
  const press = (hook, notificationId) => act(() => hook.result.current.markAsRead(notificationId))
  const isRead = (inbox, id) =>
    inbox.result.current.notifications.find((notice) => notice.notificationId === id).readAt !== null

  it('changes the notice and the bell only after the backend has answered', async () => {
    const answer = gate()
    server.use(
      http.post('*/api/notifications/:id/read', async () => {
        await answer.opened
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const inbox = await openInbox()
    await waitFor(() => expect(bellNumber()).toBe(2))
    server.use(http.get('*/api/notifications', () => HttpResponse.json({ items: [], nextCursor: null, total: 1 }))) // after it is read
    const { hook } = openButton()
    let saving
    act(() => {
      saving = hook.result.current.markAsRead(BOOKING)
    })
    expect(hook.result.current.isSaving).toBe(true)
    expect(isRead(inbox, BOOKING)).toBe(false)
    await act(async () => {
      answer.open()
      await saving
    })
    expect(isRead(inbox, BOOKING)).toBe(true)
    expect(bellNumber()).toBe(1)
    expect(hook.result.current).toMatchObject({ isSaving: false, errorMessage: null })
  })

  it('takes the notice out of Unread, and does not count a second time', async () => {
    const inbox = await openInbox('unread')
    await waitFor(() => expect(bellNumber()).toBe(2))
    const { hook } = openButton()
    await press(hook, BOOKING)
    expect(ids(inbox)).toEqual([EVENT])
    await press(hook, BOOKING)
    expect(bellNumber()).toBe(1)
  })

  it('keeps the new number when an older count comes in after it', async () => {
    await openInbox()
    await waitFor(() => expect(bellNumber()).toBe(2))
    const older = gate()
    server.use(
      http.get(
        '*/api/notifications',
        async () => {
          await older.opened
          return HttpResponse.json({ items: [], nextCursor: null, total: 2 }) // from before the notice was read
        },
        { once: true },
      ),
    )
    const olderCount = refreshUnreadCount()
    const { hook } = openButton()
    await press(hook, BOOKING)
    expect(bellNumber()).toBe(1)
    older.open()
    await act(() => olderCount)
    await act(wait)
    expect(bellNumber()).toBe(1)
  })

  it('asks for the number again, so it is right also when the list did not know every notice', async () => {
    await openInbox()
    await waitFor(() => expect(bellNumber()).toBe(2))
    const { hook } = openButton()
    server.use(http.get('*/api/notifications', () => HttpResponse.json({ items: [], nextCursor: null, total: 5 })))
    await press(hook, BOOKING)
    await waitFor(() => expect(bellNumber()).toBe(5))
  })

  it('reports a notice that is gone', async () => {
    const { hook, onGone } = openButton()
    setMockPremium(false) // Premium ended: the backend no longer gives event notices
    await press(hook, EVENT)
    expect(onGone).toHaveBeenCalledOnce()
    expect(hook.result.current.errorMessage).toBeNull()
  })

  it('keeps the notice unread when saving fails', async () => {
    server.use(http.post('*/api/notifications/:id/read', () => HttpResponse.error()))
    const inbox = await openInbox()
    await waitFor(() => expect(bellNumber()).toBe(2))
    const { hook, onGone } = openButton()
    await press(hook, BOOKING)
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')
    expect(isRead(inbox, BOOKING)).toBe(false)
    expect(bellNumber()).toBe(2)
    expect(onGone).not.toHaveBeenCalled()
  })

  it('changes nothing for another customer when the answer comes late', async () => {
    const answer = gate()
    server.use(
      http.post('*/api/notifications/:id/read', async () => {
        await answer.opened
        return new HttpResponse(null, { status: 404 })
      }),
    )
    const { hook, onGone } = openButton()
    let saving
    act(() => {
      saving = hook.result.current.markAsRead(BOOKING)
    })
    act(() => signIn('another-customer'))
    await act(async () => {
      answer.open()
      await saving
    })
    expect(onGone).not.toHaveBeenCalled()
    expect(hook.result.current).toMatchObject({ isSaving: false, errorMessage: null })
  })
})

describe('useUnreadCount', () => {
  const comeBackToTab = () => document.dispatchEvent(new Event('visibilitychange')) // jsdom's tab is always visible
  const answerCount = (total) =>
    server.use(http.get('*/api/notifications', () => HttpResponse.json({ items: [], nextCursor: null, total })))

  it('asks again when the customer comes back to the tab, and keeps the number when that fails', async () => {
    const bell = renderHook(() => useUnreadCount())
    await waitFor(() => expect(bell.result.current.unreadCount).toBe(2))
    answerCount(5)
    comeBackToTab()
    await waitFor(() => expect(bell.result.current.unreadCount).toBe(5))

    let asked = false
    server.use(
      http.get('*/api/notifications', () => {
        asked = true
        return HttpResponse.error()
      }),
    )
    comeBackToTab()
    await waitFor(() => expect(asked).toBe(true))
    await act(wait)
    expect(bell.result.current.unreadCount).toBe(5)
  })

  it('drops a slow answer when the number was asked again after it', async () => {
    const slow = gate()
    let calls = 0
    server.use(
      http.get('*/api/notifications', async () => {
        calls += 1
        const total = calls === 1 ? 1 : 2
        if (total === 1) await slow.opened
        return HttpResponse.json({ items: [], nextCursor: null, total })
      }),
    )
    const first = refreshUnreadCount()
    await vi.waitFor(() => expect(calls).toBe(1))
    await refreshUnreadCount()
    expect(bellNumber()).toBe(2)
    slow.open()
    await first
    expect(bellNumber()).toBe(2)
  })

  it('drops an answer for the customer who was signed in before', async () => {
    const first = gate()
    let firstAsked = false
    let firstAnswered = false
    server.use(
      http.get('*/api/notifications', async ({ request }) => {
        if (request.headers.get('Authorization') !== 'Bearer first') {
          return HttpResponse.json({ items: [], nextCursor: null, total: 1 })
        }
        firstAsked = true
        await first.opened
        firstAnswered = true
        return HttpResponse.json({ items: [], nextCursor: null, total: 9 })
      }),
    )
    signIn('first')
    const bell = renderHook(() => useUnreadCount())
    await waitFor(() => expect(firstAsked).toBe(true))
    act(() => signIn('second'))
    await waitFor(() => expect(bell.result.current.unreadCount).toBe(1))
    await act(async () => {
      first.open()
      await vi.waitFor(() => expect(firstAnswered).toBe(true))
      await wait()
    })
    expect(bell.result.current.unreadCount).toBe(1)
  })
})
