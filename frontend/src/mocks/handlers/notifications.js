import { http, HttpResponse, ws } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { EVENTS, isMockPremium } from './events'

// Mocks for notifications (card #46), from the API contract (Internal 9a and 9a.1):
//   GET /notifications  ·  POST /notifications/{id}/read  ·  WS /ws/notifications
//
// Starts with one notice of each kind; the booking and the event notice are unread.
// The socket answers the first message { type: 'auth', accessToken } with 'auth.ok' and, the first time,
// sends one live notice: the hotel confirmed a booking. A wrong first message closes it with 4401.
// Without Premium (setMockPremium(false) in events.js) the event notices are hidden.
// Kept in memory: a page reload starts again.

const url = (path) => `${API_BASE_URL}${path}`
const minutesAgo = (minutes) => new Date(Date.now() - minutes * 60_000).toISOString()

// A grey square with one letter, so the mocks need no image files.
const logo = (letter) =>
  `data:image/svg+xml,${encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 40"><rect width="40" height="40" fill="#ddd"/><text x="20" y="26" text-anchor="middle">${letter}</text></svg>`,
  )}`

function firstNotices() {
  const { eventId, name, cityId, location, startsAt } = EVENTS[0]
  return [
    {
      notificationId: 'mock-notice-booking',
      kind: 'BOOKING',
      title: 'Booking cancelled',
      body: 'Your booking at Ben Thanh Guesthouse was cancelled. Return payout: pending.',
      createdAt: minutesAgo(10),
      readAt: null,
      booking: {
        orderId: 'mock-bk-past-cancelled',
        bookingRef: 'bkg_mock_0005',
        bookingStatus: 'CANCELLED',
        returnPayoutStatus: 'PENDING',
        cancellationStatus: null,
      },
    },
    {
      notificationId: 'mock-notice-event',
      kind: 'EVENT',
      title: `${name} is coming up`,
      body: 'Two places to stay in Sydney.',
      createdAt: minutesAgo(60),
      readAt: null,
      event: { eventId, name, cityId, location, startsAt },
      suggestions: [
        {
          providerId: 'mock-harborview-hostel', name: 'Harborview Hostel', logoUrl: logo('H'), type: 'MOTEL_HOSTEL',
          overallRating: 4.6, pricePerNight: { amount: 12000, currency: 'AUD' }, roomName: 'Single/Twin Bed', roomType: 'SINGLE_TWIN',
        },
        {
          // No ratings yet: the page shows "No ratings yet", not 0 stars.
          providerId: 'mock-bondi-coast-suites', name: 'Bondi Coast Suites', logoUrl: logo('B'), type: 'RESORT',
          overallRating: null, pricePerNight: { amount: 24500, currency: 'AUD' }, roomName: 'Double Bed', roomType: 'DOUBLE',
        },
      ],
      searchLink: `/search?cityId=${cityId}`,
    },
    {
      notificationId: 'mock-notice-membership',
      kind: 'SUBSCRIPTION',
      title: 'Premium expired',
      body: 'Your Premium membership has expired. Renew for USD 100 / year to keep access to regional events.',
      createdAt: minutesAgo(3 * 24 * 60),
      readAt: minutesAgo(2 * 24 * 60),
      subscription: { activeTo: minutesAgo(3 * 24 * 60).slice(0, 10) },
    },
  ]
}

const liveNotice = () => ({
  notificationId: 'mock-notice-live',
  kind: 'BOOKING',
  title: 'Booking confirmed',
  body: 'Harborview Hostel confirmed your booking.',
  createdAt: new Date().toISOString(),
  readAt: null,
  booking: {
    orderId: 'mock-bk-pending',
    bookingRef: 'bkg_mock_0001',
    bookingStatus: 'CONFIRMED',
    returnPayoutStatus: null,
    cancellationStatus: null,
  },
})

let notices = firstNotices() // newest first
export function resetNotificationMocks() {
  notices = firstNotices()
}

// Event notices need Premium. They are only hidden, not deleted: after a renewal they are back.
const visibleNotices = () => notices.filter((notice) => notice.kind !== 'EVENT' || isMockPremium())

const socket = ws.link(`*${API_PATHS.notifications.socket}`)

// The first message must be { type: 'auth', accessToken: '…' }.
function isAuthMessage(data) {
  try {
    const { type, accessToken } = JSON.parse(data)
    return type === 'auth' && Boolean(accessToken)
  } catch {
    return false
  }
}

export const notificationHandlers = [
  // `total` counts what the filter matches, so with unreadOnly=true it is the number on the bell.
  http.get(url(API_PATHS.notifications.list), ({ request }) => {
    const unreadOnly = new URL(request.url).searchParams.get('unreadOnly') === 'true'
    const items = visibleNotices().filter((notice) => !unreadOnly || notice.readAt === null)
    return HttpResponse.json({ items, nextCursor: null, total: items.length })
  }),

  // Marking a notice twice is fine: it keeps the first readAt.
  http.post(url('/notifications/:notificationId/read'), ({ params }) => {
    const found = visibleNotices().find((notice) => notice.notificationId === params.notificationId)
    if (!found) {
      return HttpResponse.json(
        { code: 'NOTIFICATION_NOT_FOUND', message: 'This notification does not exist.', details: [] }, // code proposed in PR #62
        { status: 404 },
      )
    }
    const read = { ...found, readAt: found.readAt ?? new Date().toISOString() }
    notices = notices.map((notice) => (notice === found ? read : notice))
    return new HttpResponse(null, { status: 204 })
  }),

  socket.addEventListener('connection', ({ client }) => {
    const send = (message) => client.send(JSON.stringify(message))
    let isSignedIn = false

    client.addEventListener('message', ({ data }) => {
      if (isSignedIn) return // after signing in, the browser only sends "pong"
      if (!isAuthMessage(data)) {
        client.close(4401, 'Not signed in')
        return
      }
      isSignedIn = true
      send({ type: 'auth.ok', expiresAt: new Date(Date.now() + 15 * 60_000).toISOString() })

      // Like the backend: first save the notice in the list, then push it. Only once, not on every reconnect.
      if (notices.some((notice) => notice.notificationId === 'mock-notice-live')) return
      const notification = liveNotice()
      notices = [notification, ...notices]
      send({ type: 'notification.created', notification })
    })
  }),
]
