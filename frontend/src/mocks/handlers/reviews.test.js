import { beforeEach, describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { resetReviewMocks } from './reviews'

// The review mocks must answer like the API contract (Internal 6a).

const NEW_REVIEW = {
  providerId: 'mock-saigon-river-boutique',
  bookingRef: 'bkg_mock_0003',
  overall: 4,
  comment: 'Great stay.',
  subcategories: {
    service: { stars: 4, feedbackOptions: ['SERVICE_HIGH_2'] },
    friendliness: { stars: 5, feedbackOptions: [] },
    room: { stars: 3, feedbackOptions: ['ROOM_MID_1'] },
  },
}

const list = () => httpClient.get(API_PATHS.reviews.mine)
const create = (changes) => httpClient.post(API_PATHS.reviews.create, { ...NEW_REVIEW, ...changes })
const edit = (id, body) => httpClient.put(API_PATHS.reviews.byId(id), body)
const remove = (id) => httpClient.delete(API_PATHS.reviews.byId(id))

describe('review mocks', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetReviewMocks()
  })

  it('creates a review and shows it first in the list', async () => {
    await expect(create()).resolves.toMatchObject({ ...NEW_REVIEW, version: 1 })
    const { items, total } = await list()
    expect(total).toBe(2)
    expect(items[0].bookingRef).toBe('bkg_mock_0003')
  })

  it.each([
    ['no overall score', { overall: undefined }, 'overall'],
    ['a missing category', { subcategories: { ...NEW_REVIEW.subcategories, room: undefined } }, 'subcategories.room.stars'],
    [
      'an option from another star group',
      { subcategories: { ...NEW_REVIEW.subcategories, service: { stars: 2, feedbackOptions: ['SERVICE_HIGH_2'] } } },
      'subcategories.service.feedbackOptions',
    ],
    ['more than 1,000 words', { comment: 'word '.repeat(1001) }, 'comment'],
  ])('rejects %s', async (_name, changes, field) => {
    await expect(create(changes)).rejects.toMatchObject({ status: 400, code: 'VALIDATION_FAILED', details: [{ field }] })
  })

  it('accepts exactly 1,000 words', async () => {
    await expect(create({ comment: 'word '.repeat(1000) })).resolves.toMatchObject({ version: 1 })
  })

  it('says why a booking cannot be reviewed', async () => {
    await expect(create({ bookingRef: 'bkg_mock_0001' })).rejects.toMatchObject({
      status: 403,
      code: 'REVIEW_NOT_ELIGIBLE',
      details: [{ issue: 'STAY_NOT_STARTED' }],
    })
  })

  it('changes only the fields that are sent, and refuses an old version', async () => {
    const updated = await edit('mock-review-1', { version: 1, overall: 2 })
    expect(updated).toMatchObject({ version: 2, overall: 2, subcategories: { service: { stars: 5 } } })
    expect(updated.comment).toContain('Clean rooms')
    await expect(edit('mock-review-1', { version: 1, overall: 3 })).rejects.toMatchObject({ status: 409, code: 'VERSION_CONFLICT' })
  })

  it('allows one review per booking, and a new one after deleting it', async () => {
    const again = { bookingRef: 'bkg_mock_0006' }
    await expect(create(again)).rejects.toMatchObject({ status: 409, code: 'REVIEW_EXISTS' })
    await remove('mock-review-1')
    await expect(list()).resolves.toMatchObject({ items: [], total: 0 })
    await expect(create(again)).resolves.toMatchObject({ version: 1 })
  })

  it('answers 404 for an unknown review', async () => {
    await expect(edit('nope', { version: 1 })).rejects.toMatchObject({ status: 404, code: 'REVIEW_NOT_FOUND' })
    await expect(remove('nope')).rejects.toMatchObject({ status: 404, code: 'REVIEW_NOT_FOUND' })
  })

  it('moves the stay in My bookings when its review is written or deleted', async () => {
    const groups = async () => {
      const { notReviewed, past } = await httpClient.get(API_PATHS.bookings.mine)
      const refs = (bookings) => bookings.map((booking) => booking.bookingRef)
      return { notReviewed: refs(notReviewed), past: refs(past) }
    }
    expect(await groups()).toEqual({
      notReviewed: ['bkg_mock_0003', 'bkg_mock_0004'],
      past: ['bkg_mock_0005', 'bkg_mock_0006'],
    })

    const { reviewId } = await create()
    expect(await groups()).toEqual({
      notReviewed: ['bkg_mock_0004'],
      past: ['bkg_mock_0003', 'bkg_mock_0005', 'bkg_mock_0006'],
    })
    expect((await httpClient.get(API_PATHS.bookings.mine)).past[0].reviewId).toBe(reviewId)

    await remove(reviewId)
    await remove('mock-review-1')
    expect(await groups()).toEqual({
      notReviewed: ['bkg_mock_0003', 'bkg_mock_0004', 'bkg_mock_0006'],
      past: ['bkg_mock_0005'], // cancelled: can't be reviewed
    })
  })
})
