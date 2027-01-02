import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { ALL_MOCK_BOOKINGS, MOCK_BOOKINGS } from '../data/bookingData'
import { MOCK_PROVIDERS, ROOM_NAMES } from '../data/searchData'
import { mockReviewIdOf } from './reviews'

// Mocks for booking (card #45), from the API contract:
//   POST /orders (§7g)  ·  GET /bookings/me (§7f)  ·  POST /orders/{id}/cancel (§7h)  ·  GET /orders/{id} (§7j, our bookings only)
//
// Things to try:
//   POST /orders      → prices come from the search mock's rooms (nights × quantity × price per night).
//                       Room "mock-bc-double" (Bondi Coast Suites) answers 409 INSUFFICIENT_AVAILABILITY.
//   cancel            → "mock-bk-pending" works (202). Leave the page and come back: My bookings still says
//                       "Cancellation requested" (cancellationStatus REQUESTED), until the page is reloaded.
//                       "mock-bk-active" fails: its stay has already started (409 CANCELLATION_WINDOW_CLOSED).
//   GET /bookings/me  → follows the mock reviews: a stay with a review is in Past, without one in Not Reviewed.
//   GET /orders/{id}  → only for the mock bookings above; any other id falls through to the payment mocks.

const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = []) => HttpResponse.json({ code, message, details }, { status })
const today = () => new Date().toISOString().slice(0, 10)

const openCancellations = new Set() // order ids with a cancellation that PP has not answered yet
export const resetBookingMocks = () => openCancellations.clear()

function findRoom(providerId, roomId) {
  const provider = MOCK_PROVIDERS.find((p) => p.providerId === providerId)
  const room = provider?.roomSummaries.find((r) => r.roomId === roomId)
  return provider && room ? { provider, room } : null
}

const nightsBetween = (a, b) => Math.round((Date.parse(b) - Date.parse(a)) / 86_400_000)

// Like the backend: the review id, and REQUESTED while a cancellation waits for PP (contract 7f, 7h).
const withReview = (booking) => ({
  ...booking,
  reviewId: mockReviewIdOf(booking.bookingRef),
  cancellationStatus: openCancellations.has(booking.orderId) ? 'REQUESTED' : booking.cancellationStatus,
})

// The groups of My bookings, newest stay first. Like the backend: a finished stay is in Not Reviewed until it has a
// review. A cancelled booking can't be reviewed, so it is always in Past.
function myBookings() {
  const finished = [...MOCK_BOOKINGS.notReviewed, ...MOCK_BOOKINGS.past]
    .map(withReview)
    .sort((a, b) => b.checkIn.localeCompare(a.checkIn))
  const isWaiting = (booking) => booking.status !== 'CANCELLED' && booking.reviewId === null
  return {
    pendingActive: MOCK_BOOKINGS.pendingActive.map(withReview),
    notReviewed: finished.filter(isWaiting),
    past: finished.filter((booking) => !isWaiting(booking)),
  }
}

export const bookingHandlers = [
  http.post(url(API_PATHS.orders.create), async ({ request }) => {
    const body = await request.json()
    const { providerId, roomId, checkIn, checkOut, quantity, adults, children, guestName } = body

    const nights = nightsBetween(checkIn, checkOut)
    if (!(nights > 0)) return error(400, 'VALIDATION_FAILED', 'checkOut must be after checkIn.', [{ field: 'checkOut', issue: 'must_be_after_checkIn' }])
    if (quantity > adults + children) {
      return error(400, 'VALIDATION_FAILED', 'quantity must not exceed adults + children.', [{ field: 'quantity', issue: 'exceeds_guests' }])
    }
    if (!guestName?.trim()) return error(400, 'VALIDATION_FAILED', 'guestName is required.', [{ field: 'guestName', issue: 'required' }])

    const found = findRoom(providerId, roomId)
    if (!found) return error(404, 'NOT_FOUND', 'Unknown provider or room.')
    if (roomId === 'mock-bc-double') return error(409, 'INSUFFICIENT_AVAILABILITY', 'These rooms are no longer available for your dates.')

    const { provider, room } = found
    const { currency, amount } = room.pricePerNight
    const subtotal = { amount: amount * nights * quantity, currency }
    return HttpResponse.json(
      {
        orderId: `mock-order-${Date.now()}`,
        status: 'DRAFT',
        providerId,
        providerName: provider.name,
        roomId,
        roomName: ROOM_NAMES[room.roomType] ?? room.roomType,
        checkIn,
        checkOut,
        nights,
        quantity,
        adults,
        children,
        timeZone: 'UTC',
        membershipAtQuote: 'STANDARD',
        price: { subtotal, discount: { amount: 0, currency }, total: subtotal },
        expiresAt: new Date(Date.now() + 15 * 60 * 1000).toISOString(),
      },
      { status: 201 },
    )
  }),

  http.get(url(API_PATHS.bookings.mine), () => HttpResponse.json(myBookings())),

  http.post(url('/orders/:orderId/cancel'), ({ params }) => {
    const booking = ALL_MOCK_BOOKINGS.find((b) => b.orderId === params.orderId)
    if (!booking) return error(404, 'ORDER_NOT_FOUND', 'No such order.')
    const isOpen = openCancellations.has(booking.orderId)
    if (isOpen || !['PENDING_APPROVAL', 'CONFIRMED'].includes(booking.status)) return error(409, 'NOT_CANCELLABLE', 'This booking cannot be cancelled.')
    if (booking.checkIn <= today()) return error(409, 'CANCELLATION_WINDOW_CLOSED', 'The first stay day has started.')
    openCancellations.add(booking.orderId)
    return HttpResponse.json({ orderId: booking.orderId, bookingRef: booking.bookingRef, cancellationStatus: 'REQUESTED' }, { status: 202 })
  }),

  // Only our own mock bookings; everything else is answered by the payment mocks (registered after this one).
  http.get(url('/orders/:orderId'), ({ params }) => {
    const booking = ALL_MOCK_BOOKINGS.find((b) => b.orderId === params.orderId)
    if (!booking) return undefined
    return HttpResponse.json({
      ...withReview(booking),
      paymentStatus: 'SUCCEEDED',
      failureReason: null,
      expiresAt: new Date(Date.now() + 15 * 60 * 1000).toISOString(),
    })
  }),
]
