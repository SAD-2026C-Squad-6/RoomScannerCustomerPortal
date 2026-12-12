// Placeholder component. Dates, rooms, guests, price and "Request booking" are built in card #45
// (useBookingForm, useBookingQuote → POST /orders → write the booking draft).
// It gets the ids from the page as props: the Booking module never imports the Room module.
export function BookingPanel({ providerId, roomId }) {
  return (
    <aside aria-label="Booking panel">
      <h2>Book this room</h2>
      <p>{providerId && roomId ? 'Coming in card #45.' : 'Choose a room first.'}</p>
    </aside>
  )
}
