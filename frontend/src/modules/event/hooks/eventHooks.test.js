import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { EVENTS, resetEventMocks, setMockPremium } from '../../../mocks/handlers/events'
import { server } from '../../../mocks/server'
import { toEventParams } from '../services/eventService'
import { useEventCities } from './useEventCities'
import { useEvents } from './useEvents'
import { useFavorite } from './useFavorite'

const [JAZZ, DESIGN, HUNG_KINGS] = EVENTS // the mocks start with Hung Kings as the only favourite
const ids = (hook) => hook.result.current.events.map((event) => event.eventId)

async function openList(props) {
  const hook = renderHook((current) => useEvents(current), { initialProps: { view: 'all', ...props } })
  await waitFor(() => expect(hook.result.current.status).not.toBe('loading'))
  return hook
}

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks()
})
afterEach(cleanup)

describe('toEventParams', () => {
  it('sends only the filled filters, and the day as 00:00 in the browser time zone', () => {
    expect(toEventParams({ cityId: '', fromDate: '' })).toEqual({})
    expect(toEventParams({ cityId: 'AU-SYD', fromDate: '2027-05-01' }, 'abc')).toEqual({
      cityId: 'AU-SYD',
      from: new Date(2027, 4, 1).toISOString(),
      cursor: 'abc',
    })
  })
})

describe('useEvents', () => {
  it('starts a new list when the filter or the view changes', async () => {
    const hook = await openList()
    expect(hook.result.current.events).toHaveLength(4)
    hook.rerender({ view: 'all', cityId: 'AU-MEL' })
    await waitFor(() => expect(ids(hook)).toEqual([DESIGN.eventId]))
    hook.rerender({ view: 'favorites' })
    await waitFor(() => expect(ids(hook)).toEqual([HUNG_KINGS.eventId]))
  })

  it('adds the next page, and keeps the events when that page fails', async () => {
    let isDown = true
    server.use(
      http.get('*/api/events', ({ request }) => {
        const cursor = new URL(request.url).searchParams.get('cursor')
        if (!cursor) return HttpResponse.json({ items: [JAZZ], nextCursor: 'page-2', total: null })
        if (isDown) return HttpResponse.error()
        return HttpResponse.json({ items: [DESIGN], nextCursor: null, total: null })
      }),
    )
    const hook = await openList()
    await act(() => hook.result.current.loadMore())
    expect(ids(hook)).toEqual([JAZZ.eventId])
    expect(hook.result.current).toMatchObject({ status: 'success', hasMore: true })
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')

    isDown = false
    await act(() => hook.result.current.loadMore())
    expect(ids(hook)).toEqual([JAZZ.eventId, DESIGN.eventId])
    expect(hook.result.current).toMatchObject({ hasMore: false, errorMessage: null })
  })

  it('drops a late answer for an earlier filter', async () => {
    let answerSydney
    const sydneyMayAnswer = new Promise((resolve) => {
      answerSydney = resolve
    })
    let sydneyAnswered = false
    server.use(
      http.get('*/api/events', async ({ request }) => {
        if (new URL(request.url).searchParams.get('cityId') !== 'AU-SYD') {
          return HttpResponse.json({ items: [DESIGN], nextCursor: null, total: null })
        }
        await sydneyMayAnswer
        sydneyAnswered = true
        return HttpResponse.json({ items: [JAZZ], nextCursor: null, total: null })
      }),
    )
    const hook = renderHook((props) => useEvents(props), { initialProps: { view: 'all', cityId: 'AU-SYD' } })
    hook.rerender({ view: 'all', cityId: 'AU-MEL' })
    await waitFor(() => expect(ids(hook)).toEqual([DESIGN.eventId]))
    await act(async () => {
      answerSydney()
      await vi.waitFor(() => expect(sydneyAnswered).toBe(true))
      await new Promise((resolve) => setTimeout(resolve, 50)) // time for the answer to reach the hook
    })
    expect(ids(hook)).toEqual([DESIGN.eventId])
  })

  it('reports that Premium is required', async () => {
    setMockPremium(false)
    const hook = await openList()
    expect(hook.result.current).toMatchObject({ status: 'premiumRequired', events: [], errorMessage: null })
  })

  it('shows a favourite in the list, and takes a removed one out of Favorites', async () => {
    const all = await openList()
    act(() => all.result.current.updateFavoriteInList(JAZZ.eventId, true))
    expect(all.result.current.events[0].isFavorite).toBe(true)

    const favorites = await openList({ view: 'favorites' })
    act(() => favorites.result.current.updateFavoriteInList(HUNG_KINGS.eventId, false))
    expect(favorites.result.current.events).toEqual([])
  })
})

describe('useFavorite', () => {
  function openButton() {
    const report = { onChange: vi.fn(), onGone: vi.fn(), onPremiumRequired: vi.fn() }
    return { report, hook: renderHook(() => useFavorite(report)) }
  }
  const press = (hook, event) => act(() => hook.result.current.toggle(event))

  it('saves a favourite and removes it again', async () => {
    const { report, hook } = openButton()
    await press(hook, { eventId: JAZZ.eventId, isFavorite: false })
    expect(report.onChange).toHaveBeenLastCalledWith(JAZZ.eventId, true)
    expect(ids(await openList({ view: 'favorites' }))).toContain(JAZZ.eventId)

    await press(hook, { eventId: JAZZ.eventId, isFavorite: true })
    expect(report.onChange).toHaveBeenLastCalledWith(JAZZ.eventId, false)
    expect(ids(await openList({ view: 'favorites' }))).not.toContain(JAZZ.eventId)
  })

  it('reports an event that is gone, and Premium that has ended', async () => {
    const { report, hook } = openButton()
    await press(hook, { eventId: 'nope', isFavorite: false })
    expect(report.onGone).toHaveBeenCalledWith('nope')
    setMockPremium(false)
    await press(hook, { eventId: JAZZ.eventId, isFavorite: false })
    expect(report.onPremiumRequired).toHaveBeenCalledOnce()
    expect(report.onChange).not.toHaveBeenCalled()
  })

  it('keeps any other failure next to the button', async () => {
    server.use(http.post('*/api/events/:eventId/favorite', () => HttpResponse.error()))
    const { report, hook } = openButton()
    await press(hook, { eventId: JAZZ.eventId, isFavorite: false })
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')
    expect(hook.result.current.isSaving).toBe(false)
    expect(report.onChange).not.toHaveBeenCalled()
  })
})

describe('useEventCities', () => {
  it('gives the city name, and null when it is not known', async () => {
    const hook = renderHook(() => useEventCities())
    await waitFor(() => expect(hook.result.current.cityNameOf('AU-SYD')).toBe('Sydney'))
    expect(hook.result.current.cityNameOf('XX')).toBeNull()
  })
})
