package com.roomscanner.fakepp;

/**
 * What happened to a booking request, so the messages PP sends by itself can follow (#119): the receptionist's
 * outcome, a rejection's outcome and the return payouts. Called once per change, never for a repeat.
 */
interface BookingNews {

    /** booking.create reserved the rooms: the receptionist still has to confirm or reject. */
    void accepted(Bookings.Booking booking);

    /** booking.create was refused after payment: PP reports it as a REJECTED outcome (7c, 7e). */
    void refused(Bookings.CreateRequest request, PartnerFailure refusal);

    /** The customer cancelled: the return payout goes on from PENDING. */
    void cancelledByCustomer(Bookings.Booking booking);

    BookingNews NONE = new BookingNews() {
        @Override
        public void accepted(Bookings.Booking booking) {
        }

        @Override
        public void refused(Bookings.CreateRequest request, PartnerFailure refusal) {
        }

        @Override
        public void cancelledByCustomer(Bookings.Booking booking) {
        }
    };
}
