import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { resetEventMocks, setMockPremium } from '../../../mocks/handlers/events'
import { resetNotificationMocks } from '../../../mocks/handlers/notifications'
import { server } from '../../../mocks/server'
import { useAuthStore } from '../../../shared/state/authStore'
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

// An answer that waits until the test lets it go.
function gate() {
  let open
  const opened = new Promise((resolve) => {
    open = resolve
  })
  return { open, opened }
}

async function openInbox(view = 'all') {
  const hook = renderHook((props) => useNotifications(props), { initialProps: { view } })
  await waitFor(() => expect(hook.result.current.status).not.toBe('loading'))
  return hook
}

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks()
  setMockPremium(true) // without Premium there is no event notice
  resetNotificationMocks()
  signIn('mock-access-token')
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
    server.use(
      http.get('*/api/notifications', ({ request }) => {
        const params = new URL(request.url).searchParams
        if (params.has('unreadOnly')) return HttpResponse.json({ items: [], nextCursor: null, total: 2 })
        if (!params.has('cursor')) return HttpResponse.json({ items: [{ notificationId: 'n1', readAt: null }], nextCursor: 'page-2', total: 2 })
        if (isDown) return HttpResponse.error()
        return HttpResponse.json({ items: [{ notificationId: 'n2', readAt: null }], nextCursor: null, total: 2 })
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
    const hook = renderHook(() => useNotifications({ view: 'all' }))
    act(() => useNotificationStore.getState().addPushed({ notificationId: 'live', readAt: null }))
    answer.open()
    await waitFor(() => expect(hook.result.current.status).toBe('success'))
    expect(ids(hook).toSorted()).toEqual(['live', 'n1'])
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
    const hook = renderHook((props) => useNotifications(props), { initialProps: { view: 'all' } })
    hook.rerender({ view: 'unread' })
    await waitFor(() => expect(ids(hook)).toEqual(['unread']))
    await act(async () => {
      all.open()
      await vi.waitFor(() => expect(allAnswered).toBe(true))
      await wait()
    })
    expect(ids(hook)).toEqual(['unread'])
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
