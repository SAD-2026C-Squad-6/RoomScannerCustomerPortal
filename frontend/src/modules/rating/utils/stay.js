// The hotel and the dates of a booking, for a review: a review itself only has a `bookingRef`.
// null when there is no booking.
export const stayOf = (booking) =>
  booking ? { providerName: booking.providerName, checkIn: booking.checkIn, checkOut: booking.checkOut } : null

export const findBooking = (bookings, bookingRef) => bookings.find((booking) => booking.bookingRef === bookingRef) ?? null
