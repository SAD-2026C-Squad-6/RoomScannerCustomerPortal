// How many booking notices there are. It goes up when the hotel confirms, rejects or cancels something, so a page that
// shows bookings knows when to load again. The number also goes up for an older notice that arrives late.
export const countBookingNotices = (state) => state.items.filter((notice) => notice.kind === 'BOOKING').length

// The same for one booking.
export const countNoticesOf = (orderId) => (state) =>
  state.items.filter((notice) => notice.kind === 'BOOKING' && notice.booking?.orderId === orderId).length
