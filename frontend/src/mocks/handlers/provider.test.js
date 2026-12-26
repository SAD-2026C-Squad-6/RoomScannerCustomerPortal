import { describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { MOCK_PROVIDERS } from '../data/searchData'

// Checks the provider page's mocks against the External contract §4 (rooms) and §6b (rating statistics).

const STAY = { checkIn: '2099-01-15', checkOut: '2099-01-18' }
const getRooms = (providerId, search) =>
  httpClient.get(API_PATHS.providers.rooms(providerId), { params: { cityId: 'VN-HCM', ...STAY, ...search } }).then((body) => body.rooms)
const getRatings = (providerId, commentsCursor) =>
  httpClient.get(API_PATHS.providers.ratingStats(providerId), { params: { commentsCursor } })

describe('GET /providers/{id}/rooms mock', () => {
  it('answers with the fields of the contract (and a description), for every provider', async () => {
    for (const { providerId, cityId, roomSummaries } of MOCK_PROVIDERS) {
      const rooms = await getRooms(providerId, { cityId })
      expect(rooms.map((room) => room.roomId)).toEqual(roomSummaries.map((room) => room.roomId))
      expect(Object.keys(rooms[0]).sort()).toEqual(
        ['amenities', 'branchId', 'description', 'images', 'name', 'premiumDiscount', 'pricePerNight', 'quantityAvailable', 'roomId'],
      )
    }
  })

  it('lists only the rooms that match the filters or the keyword', async () => {
    const names = async (search) => (await getRooms('mock-mai-house', search)).map((room) => room.name)
    expect(await names()).toEqual(['Single/Twin Bed', 'Double Bed'])
    expect(await names({ amenities: 'KITCHEN' })).toEqual(['Double Bed'])
    expect(await names({ keyword: 'single' })).toEqual(['Single/Twin Bed'])
    expect(await names({ amenities: 'KITCHEN', roomTypes: 'SINGLE_TWIN' })).toHaveLength(2) // OR
    expect(await names({ keyword: 'mai' })).toHaveLength(2) // the name matches: all its rooms
  })

  it('has rooms with 3, 1 and 0 photos, and both kinds of Premium discount', async () => {
    const maiHouse = await getRooms('mock-mai-house')
    expect(maiHouse.map((room) => room.images.length)).toEqual([1, 0])
    const [twin, double] = await getRooms('mock-harborview-hostel', { cityId: 'AU-SYD' })
    expect(twin.images).toHaveLength(3)
    expect([twin.premiumDiscount.type, double.premiumDiscount]).toEqual(['PERCENT', null])
    const quay = await getRooms('mock-circular-quay-hotel', { cityId: 'AU-SYD' })
    expect(quay[1].premiumDiscount).toMatchObject({ type: 'FIXED', value: 4000, currency: 'USD' })
  })

  it('needs a city, and knows its providers', async () => {
    await expect(getRooms('mock-mai-house', { cityId: undefined })).rejects.toMatchObject({ status: 400 })
    await expect(getRooms('nobody')).rejects.toMatchObject({ status: 404 })
  })
})

describe('GET /providers/{id}/rating-stats mock', () => {
  it('gives the average and the percentage of every feedback option', async () => {
    const stats = await getRatings('mock-harborview-hostel')
    expect(stats).toMatchObject({ overall: { average: 4.6, count: 128 }, totalReviews: 128 })
    expect(stats.subcategories.service.average).toBe(4.5)
    expect(stats.subcategories.service.feedback).toHaveLength(6)
    expect(stats.subcategories.service.feedback).toContainEqual(
      { optionCode: 'SERVICE_HIGH_1', label: 'The food is delicious', count: 77, percent: 60 },
    )
  })

  it('pages the reviews by 20, newest first, without repeating one', async () => {
    const reviews = []
    let cursor
    do {
      const page = await getRatings('mock-harborview-hostel', cursor)
      expect(page.comments.length).toBeLessThanOrEqual(20)
      reviews.push(...page.comments)
      cursor = page.commentsCursor
    } while (cursor)
    expect(new Set(reviews.map((review) => review.reviewId)).size).toBe(128)
    expect(reviews[0].createdAt > reviews[127].createdAt).toBe(true)
  })

  it('has no average without reviews', async () => {
    const stats = await getRatings('mock-banana-leaf-homestay')
    expect(stats).toMatchObject({ overall: { average: null, count: 0 }, totalReviews: 0, comments: [], commentsCursor: null })
  })
})
