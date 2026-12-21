import { http, HttpResponse } from 'msw'
import { API_BASE_URL } from '../../shared/config/apiPaths'
import { FEEDBACK, REVIEWS } from '../data/reviewData'
import { PREMIUM_DISCOUNTS, ROOM_DESCRIPTIONS, roomPhotos } from '../data/roomData'
import { MOCK_PROVIDERS, ROOM_NAMES } from '../data/searchData'
import { error, matchingRooms, searchError } from './searchRules'

// Mocks for the provider page and the room page (card #45):
//   GET /providers/{id}/rooms         (External §4)   → the provider's rooms that match the search
//   GET /providers/{id}/rating-stats  (External §6b)  → statistics and 20 reviews at a time, newest first
//
// Things to try (from Search). Ratings and reviews need signing in:
//   Harborview Hostel (Sydney)                → 128 reviews
//   Orchid Alley Homestay, Nha Be Garden Motel → 3 and 2 reviews: no "See all reviews"
//   Banana Leaf Homestay                      → no ratings yet
//   Circular Quay Hotel (Sydney)              → "See all reviews", then "Load more reviews" twice: the reviews have
//                                               "changed" (COMMENTS_CHANGED), so the list starts again with a message
//   Harborview Hostel's Single/Twin Bed, Circular Quay Hotel's Double Bed → Premium discount (10%, A$40)
//   Mai House (Ho Chi Minh City)              → one room with 1 photo, one without photos
//   "&keyword=timeout" added to the page's link → the rooms answer 504 PARTNER_TIMEOUT

const url = (path) => `${API_BASE_URL}${path}`
const REVIEWS_PER_PAGE = 20
const DAY = 86_400_000

const findProvider = (params) => MOCK_PROVIDERS.find((provider) => provider.providerId === params.providerId)
const notFound = () => error(404, 'NOT_FOUND', 'Unknown provider.')

// The numbers of one group (Service, Friendliness or Room).
// average: null when there are no reviews. percent = customers who chose the option ÷ all reviews.
function groupStats(average, reviews, options) {
  return {
    average,
    count: reviews,
    feedback: Object.entries(options).map(([optionCode, [label, share]]) => {
      const count = Math.round(share * reviews)
      return { optionCode, label, count, percent: reviews === 0 ? 0 : Math.round((count / reviews) * 100) }
    }),
  }
}

// The review at this place in the list: one every five days, the newest two days ago.
const reviewAt = (providerId, index) => ({
  reviewId: `mock-review-${providerId}-${index + 1}`,
  ...REVIEWS[index % REVIEWS.length],
  createdAt: new Date(Date.now() - (2 + index * 5) * DAY).toISOString(),
})

export const providerHandlers = [
  http.get(url('/providers/:providerId/rooms'), ({ request, params }) => {
    const search = new URL(request.url).searchParams
    const problem = searchError(search)
    if (problem) return problem
    const provider = findProvider(params)
    if (!provider) return notFound()

    return HttpResponse.json({
      rooms: matchingRooms(provider, search).map((room) => ({
        roomId: room.roomId,
        branchId: `${provider.providerId}-branch`,
        name: ROOM_NAMES[room.roomType],
        quantityAvailable: room.quantityAvailable,
        pricePerNight: room.pricePerNight,
        images: roomPhotos(room.roomId),
        amenities: room.amenities,
        premiumDiscount: PREMIUM_DISCOUNTS[room.roomId] ?? null,
        description: ROOM_DESCRIPTIONS[room.roomType], // not in the contract yet
      })),
    })
  }),

  http.get(url('/providers/:providerId/rating-stats'), ({ request, params }) => {
    const provider = findProvider(params)
    if (!provider) return notFound()
    const { overall, service, friendliness, room, reviews } =
      provider.rating ?? { overall: null, service: null, friendliness: null, room: null, reviews: 0 }

    // The real cursor is opaque; here it is simply the index of the next review.
    const start = Number(new URL(request.url).searchParams.get('commentsCursor') ?? 0)
    // Circular Quay Hotel: its reviews always "change" after the first 40, so it never shows more than 40.
    if (provider.providerId === 'mock-circular-quay-hotel' && start === 40) {
      return error(409, 'COMMENTS_CHANGED', 'The reviews have changed.')
    }
    const end = Math.min(start + REVIEWS_PER_PAGE, reviews)
    return HttpResponse.json({
      providerId: provider.providerId,
      overall: { average: overall, count: reviews },
      subcategories: {
        service: groupStats(service, reviews, FEEDBACK.service),
        friendliness: groupStats(friendliness, reviews, FEEDBACK.friendliness),
        room: groupStats(room, reviews, FEEDBACK.room),
      },
      totalReviews: reviews,
      comments: Array.from({ length: end - start }, (_, i) => reviewAt(provider.providerId, start + i)),
      commentsCursor: end < reviews ? String(end) : null,
    })
  }),
]
