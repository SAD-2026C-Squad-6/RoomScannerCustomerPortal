import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { axiosInstance, httpClient } from '../../shared/http/httpClient'
import { resetEventMocks, setMockPremium } from './events'
import { resetMembershipMocks } from './membership'

// The event mocks must answer like the API contract (Internal 5b).

const PREMIUM_REQUIRED = { status: 403, code: 'PREMIUM_REQUIRED' }

const list = (params) => httpClient.get(API_PATHS.events.list, { params })
const favorites = () => httpClient.get(API_PATHS.events.favorites)
const favorite = (id) => httpClient.post(API_PATHS.events.favorite(id))
const unfavorite = (id) => httpClient.delete(API_PATHS.events.favorite(id))
const ids = (page) => page.items.map((item) => item.eventId)

describe('event mocks', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetEventMocks()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('lists the events, soonest first, and marks the favourites', async () => {
    const page = await list()
    expect(ids(page)).toEqual(['mock-event-jazz', 'mock-event-design', 'mock-event-hung-kings', 'mock-event-vivid'])
    expect(page.items.map((item) => item.isFavorite)).toEqual([false, false, true, false])
  })

  it('filters by city and by date', async () => {
    const { items } = await list({ cityId: 'AU-SYD' })
    expect(items).toHaveLength(2)
    const later = await list({ cityId: 'AU-SYD', from: items[1].startsAt })
    expect(ids(later)).toEqual(['mock-event-vivid'])
  })

  it('keeps an event that is on right now, and hides it once it has ended', async () => {
    const { startsAt, endsAt } = (await list()).items[0]
    const oneSecondIn = new Date(Date.parse(startsAt) + 1000)

    expect(ids(await list({ from: oneSecondIn.toISOString() }))).toContain('mock-event-jazz')
    expect(ids(await list({ from: endsAt }))).not.toContain('mock-event-jazz')

    // Without `from`, the current time counts.
    vi.setSystemTime(oneSecondIn)
    expect(ids(await list())).toContain('mock-event-jazz')
    vi.setSystemTime(new Date(endsAt))
    expect(ids(await list())).not.toContain('mock-event-jazz')
  })

  it('adds a favourite and removes it again', async () => {
    await expect(favorite('mock-event-vivid')).resolves.toMatchObject({ eventId: 'mock-event-vivid' })
    expect(ids(await favorites())).toEqual(['mock-event-hung-kings', 'mock-event-vivid'])
    await unfavorite('mock-event-vivid')
    expect(ids(await favorites())).toEqual(['mock-event-hung-kings'])
  })

  it('answers 201 for a new favourite, and 200 with the same one the second time', async () => {
    const path = API_PATHS.events.favorite('mock-event-jazz')
    const first = await axiosInstance.post(path)
    const second = await axiosInstance.post(path)
    expect([first.status, second.status]).toEqual([201, 200])
    expect(second.data).toEqual(first.data)
  })

  it('is due now for a near event, and later for one more than two months away', async () => {
    const near = await favorite('mock-event-jazz')
    expect(near.notifyAt).toBe(near.favoritedAt)
    const far = await favorite('mock-event-vivid')
    expect(far.notifyAt > far.favoritedAt).toBe(true)
  })

  it('answers 404 for an unknown event', async () => {
    await expect(favorite('nope')).rejects.toMatchObject({ status: 404, code: 'EVENT_NOT_FOUND' })
  })

  it('opens when the customer buys Premium, like the header', async () => {
    resetMembershipMocks()
    setMockPremium(null) // as in the browser: ask the membership mock
    const membership = () => httpClient.get(API_PATHS.subscriptions.mine)
    await expect(list()).rejects.toMatchObject(PREMIUM_REQUIRED)

    await httpClient.post(API_PATHS.subscriptions.create, undefined, { headers: { 'Idempotency-Key': 'key-1' } })
    await membership()
    await membership()
    await expect(list()).rejects.toMatchObject(PREMIUM_REQUIRED) // still waiting for the payment
    expect((await membership()).membershipTier).toBe('PREMIUM')
    expect((await list()).items).toHaveLength(4)
    resetMembershipMocks()
  })

  it('needs Premium for everything except removing a favourite', async () => {
    setMockPremium(false)
    await expect(list()).rejects.toMatchObject(PREMIUM_REQUIRED)
    await expect(favorites()).rejects.toMatchObject(PREMIUM_REQUIRED)
    await expect(favorite('mock-event-jazz')).rejects.toMatchObject(PREMIUM_REQUIRED)
    await unfavorite('mock-event-hung-kings')

    setMockPremium(true)
    await expect(favorites()).resolves.toMatchObject({ items: [], total: 0 })
  })
})
