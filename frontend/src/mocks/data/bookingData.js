// Mock data for card #45 (booking), shaped like the API contract (§7f GET /bookings/me, §7g POST /orders, §7j GET /orders/{id}).
// Dates are relative to today so the groups always make sense (upcoming, in the past…).
// Money is in US cents. Each total = nights × rooms × the room's price in searchData.js.

const day = (offset) => {
  const d = new Date()
  d.setDate(d.getDate() + offset)
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}
const usd = (dollars) => ({ amount: dollars * 100, currency: 'USD' })

const booking = (fields) => ({
  bookingRef: null,
  quantity: 1,
  returnPayoutStatus: null,
  cancellationStatus: null,
  reviewId: null,
  ...fields,
})

// What each group shows (1 pending + 1 active, then 2 + 2).
export const MOCK_BOOKINGS = {
  pendingActive: [
    // PENDING_APPROVAL, stay in the future → "Request cancellation" works (202).
    booking({
      orderId: 'mock-bk-pending', bookingRef: 'bkg_mock_0001', providerId: 'mock-harborview-hostel', providerName: 'Harborview Hostel',
      roomName: 'Single/Twin Bed', checkIn: day(14), checkOut: day(17), total: usd(234), status: 'PENDING_APPROVAL',
    }),
    // CONFIRMED and the stay has already started → "Request cancellation" fails with CANCELLATION_WINDOW_CLOSED.
    booking({
      orderId: 'mock-bk-active', bookingRef: 'bkg_mock_0002', providerId: 'mock-yarra-laneway-inn', providerName: 'Yarra Laneway Inn',
      roomName: 'Double Bed', quantity: 2, checkIn: day(-1), checkOut: day(2), total: usd(738), status: 'CONFIRMED',
    }),
  ],
  notReviewed: [
    booking({
      orderId: 'mock-bk-nr-1', bookingRef: 'bkg_mock_0003', providerId: 'mock-saigon-river-boutique', providerName: 'Saigon River Boutique',
      roomName: 'Single/Twin Bed', checkIn: day(-9), checkOut: day(-7), total: usd(140), status: 'CONFIRMED',
    }),
    booking({
      orderId: 'mock-bk-nr-2', bookingRef: 'bkg_mock_0004', providerId: 'mock-bondi-coast-suites', providerName: 'Bondi Coast Suites',
      roomName: 'Double Bed', checkIn: day(-20), checkOut: day(-17), total: usd(480), status: 'CONFIRMED',
    }),
  ],
  past: [
    booking({
      orderId: 'mock-bk-past-cancelled', bookingRef: 'bkg_mock_0005', providerId: 'mock-ben-thanh-guesthouse', providerName: 'Ben Thanh Guesthouse',
      roomName: 'Single/Twin Bed', checkIn: day(-45), checkOut: day(-43), total: usd(102), status: 'CANCELLED', returnPayoutStatus: 'PENDING',
    }),
    booking({
      orderId: 'mock-bk-past-reviewed', bookingRef: 'bkg_mock_0006', providerId: 'mock-fitzroy-courtyard-lodge', providerName: 'Fitzroy Courtyard Lodge',
      roomName: 'Bunk Bed', checkIn: day(-90), checkOut: day(-87), total: usd(303), status: 'CONFIRMED', reviewId: 'mock-review-1',
    }),
  ],
}

export const ALL_MOCK_BOOKINGS = Object.values(MOCK_BOOKINGS).flat()
