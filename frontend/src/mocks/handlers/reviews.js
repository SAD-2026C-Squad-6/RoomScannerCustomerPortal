import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'

// Mocks for the customer's own reviews (card #46), from the API contract (Internal 6a):
//   GET /reviews/me  ·  POST /reviews  ·  PUT /reviews/{id}  ·  DELETE /reviews/{id}
//
// Starts with one review, "mock-review-1". Kept in memory: a page reload starts again.
// The booking numbers are the ones in the mock bookings of card #45:
//   bkg_mock_0003, bkg_mock_0004 → can be reviewed
//   bkg_mock_0006                → 409 REVIEW_EXISTS, until mock-review-1 is deleted
//   bkg_mock_0001, bkg_mock_0005 → 403 REVIEW_NOT_ELIGIBLE (stay not started, booking cancelled)

const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = []) => HttpResponse.json({ code, message, details }, { status })

const CATEGORIES = ['service', 'friendliness', 'room']
const MAX_WORDS = 1000
const NOT_ELIGIBLE = { bkg_mock_0001: 'STAY_NOT_STARTED', bkg_mock_0005: 'BOOKING_CANCELLED' }

const FIRST_REVIEW = {
  reviewId: 'mock-review-1',
  version: 1,
  providerId: 'mock-fitzroy-courtyard-lodge',
  bookingRef: 'bkg_mock_0006',
  overall: 5,
  comment: 'Clean rooms, straightforward check-in, and helpful staff at the front desk.',
  subcategories: {
    service: { stars: 5, feedbackOptions: ['SERVICE_HIGH_2'] },
    friendliness: { stars: 4, feedbackOptions: ['FRIENDLINESS_HIGH_1', 'FRIENDLINESS_HIGH_2'] },
    room: { stars: 3, feedbackOptions: [] },
  },
  createdAt: '2026-09-20T03:00:00Z',
  updatedAt: '2026-09-20T03:00:00Z',
}

let reviews = [FIRST_REVIEW] // newest first
let nextId = 2

export function resetReviewMocks() {
  reviews = [FIRST_REVIEW]
  nextId = 2
}

// The booking mock asks this, so My bookings follows the reviews: written → "Reviewed", deleted → "Not Reviewed".
export const mockReviewIdOf = (bookingRef) => reviews.find((review) => review.bookingRef === bookingRef)?.reviewId ?? null

const isStars = (value) => Number.isInteger(value) && value >= 1 && value <= 5
const starGroup = (stars) => (stars <= 2 ? 'LOW' : stars === 3 ? 'MID' : 'HIGH')
const countWords = (text) => text.split(/\s+/).filter(Boolean).length

// The first problem in a review as { field, issue }, or null when it is fine.
function findProblem({ overall, comment, subcategories }) {
  if (!isStars(overall)) return { field: 'overall', issue: 'must_be_1_to_5' }
  if (comment && countWords(comment) > MAX_WORDS) return { field: 'comment', issue: 'too_many_words' }

  for (const category of CATEGORIES) {
    const { stars, feedbackOptions = [] } = subcategories?.[category] ?? {}
    if (!isStars(stars)) return { field: `subcategories.${category}.stars`, issue: 'must_be_1_to_5' }

    // 4 stars for Service allow only SERVICE_HIGH_1 and SERVICE_HIGH_2.
    const group = `${category.toUpperCase()}_${starGroup(stars)}`
    const allowed = [`${group}_1`, `${group}_2`]
    if (feedbackOptions.some((code) => !allowed.includes(code))) {
      return { field: `subcategories.${category}.feedbackOptions`, issue: 'wrong_star_group' }
    }
  }
  return null
}

const invalid = (problem) => error(400, 'VALIDATION_FAILED', 'Please check the review.', [problem])
const notFound = () => error(404, 'REVIEW_NOT_FOUND', 'This review no longer exists.') // code proposed in our document, §7

export const reviewHandlers = [
  http.get(url(API_PATHS.reviews.mine), () =>
    HttpResponse.json({ items: reviews, nextCursor: null, total: reviews.length }),
  ),

  http.post(url(API_PATHS.reviews.create), async ({ request }) => {
    const { providerId, bookingRef, overall, comment = null, subcategories } = await request.json()
    const problem = findProblem({ overall, comment, subcategories })
    if (problem) return invalid(problem)

    const reason = NOT_ELIGIBLE[bookingRef]
    if (reason) {
      return error(403, 'REVIEW_NOT_ELIGIBLE', 'This booking cannot be reviewed.', [{ field: 'bookingRef', issue: reason }])
    }
    if (reviews.some((review) => review.bookingRef === bookingRef)) {
      return error(409, 'REVIEW_EXISTS', 'You have already reviewed this stay.')
    }

    const now = new Date().toISOString()
    const review = {
      reviewId: `mock-review-${nextId}`,
      version: 1,
      providerId,
      bookingRef,
      overall,
      comment,
      subcategories,
      createdAt: now,
      updatedAt: now,
    }
    nextId += 1
    reviews = [review, ...reviews]
    return HttpResponse.json(review, { status: 201 })
  }),

  // Only the fields that are sent change; `version` must be the one the customer last read.
  http.put(url('/reviews/:reviewId'), async ({ request, params }) => {
    const current = reviews.find((review) => review.reviewId === params.reviewId)
    if (!current) return notFound()

    const { version, overall, comment, subcategories } = await request.json()
    if (version !== current.version) {
      return error(409, 'VERSION_CONFLICT', 'This review was changed elsewhere. Reload it and try again.')
    }

    const updated = {
      ...current,
      overall: overall ?? current.overall,
      comment: comment === undefined ? current.comment : comment, // null removes the comment
      subcategories: subcategories ?? current.subcategories,
      version: current.version + 1,
      updatedAt: new Date().toISOString(),
    }
    const problem = findProblem(updated)
    if (problem) return invalid(problem)

    reviews = reviews.map((review) => (review === current ? updated : review))
    return HttpResponse.json(updated)
  }),

  http.delete(url('/reviews/:reviewId'), ({ params }) => {
    if (!reviews.some((review) => review.reviewId === params.reviewId)) return notFound()
    reviews = reviews.filter((review) => review.reviewId !== params.reviewId)
    return new HttpResponse(null, { status: 204 })
  }),
]
