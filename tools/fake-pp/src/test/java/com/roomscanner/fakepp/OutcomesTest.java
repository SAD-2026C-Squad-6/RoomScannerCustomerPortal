package com.roomscanner.fakepp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.fakepp.Bookings.Booking;
import com.roomscanner.fakepp.Bookings.CancelRequest;
import com.roomscanner.fakepp.Bookings.CreateRequest;
import com.roomscanner.fakepp.Bookings.Payment;
import com.roomscanner.fakepp.Catalogue.Money;
import com.roomscanner.fakepp.Catalogue.Quote;
import com.roomscanner.fakepp.Catalogue.QuoteRequest;
import com.roomscanner.fakepp.Outcomes.BookingOutcome;
import com.roomscanner.fakepp.Outcomes.PayoutOutcome;
import com.roomscanner.fakepp.RecordingPublisher.Message;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class OutcomesTest {

    private static final LocalDate D = LocalDate.parse("2027-01-10");
    private static final String LIV = "10000000-0000-4000-8000-000000000001";
    private static final String GUEST = "Liv Parker";
    private static final String B7_ORDER = "40000000-0000-4000-8000-000000000007";
    private static final String YARRA = "a0000000-0000-4000-8000-000000000005";
    private static final String YARRA_DOUBLE = "b0000000-0000-4000-8000-000000000005";

    private final Fixtures fixtures = TestData.fixtures();
    private final Stock stock = new Stock();
    private final Modes modes = new Modes("normal", false, "off");
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final Outcomes outcomes = new Outcomes(publisher, stock, modes, TestData.CLOCK, Duration.ZERO,
            Duration.ZERO);
    private final Catalogue catalogue = new Catalogue(fixtures, stock, modes, TestData.CLOCK);
    private final Bookings bookings = new Bookings(catalogue, stock, modes, fixtures, outcomes,
            new SeedBookings(fixtures, SeedBookings.read(TestData.JSON), D.toString(), TestData.CLOCK),
            TestData.CLOCK);

    @AfterEach
    void stop() {
        outcomes.destroy();
    }

    @Test
    void theReceptionistConfirmsANewBookingAsVersion2() throws Exception {
        String ref = bookings.create(create("order-1", 1)).bookingRef();

        List<Message> sent = publisher.await(1);

        assertThat(sent).hasSize(1);
        Message message = sent.getFirst();
        assertThat(message.topic()).isEqualTo("booking.outcome");
        assertThat(message.key()).isEqualTo("order-1");
        assertThat(message.operation()).isEqualTo("booking.outcome.record");
        BookingOutcome outcome = (BookingOutcome) message.data();
        assertThat(outcome.outcomeId()).isEqualTo(message.id()).startsWith("out_fake_");
        assertThat(outcome.bookingRef()).isEqualTo(ref);
        assertThat(outcome.version()).isEqualTo(2);
        assertThat(outcome.bookingStatus()).isEqualTo("CONFIRMED");
        assertThat(outcome.originalPaymentRef()).isEqualTo("pi_order-1");
        assertThat(bookings.find(ref).orElseThrow().status).isEqualTo("CONFIRMED");
    }

    @Test
    void inManualModeTheBookingWaitsForTheControlPage() throws Exception {
        modes.setReceptionist("manual");
        Booking booking = bookings.find(bookings.create(create("order-2", 1)).bookingRef()).orElseThrow();
        Thread.sleep(100);
        assertThat(publisher.sent).isEmpty();

        outcomes.confirm(booking);

        assertThat(publisher.sent).hasSize(1);
        assertThatThrownBy(() -> outcomes.confirm(booking)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theReceptionistRejectsAndTheMoneyGoesBack() throws Exception {
        modes.setReceptionist("reject");
        Booking booking = bookings.find(bookings.create(create("order-3", 2)).bookingRef()).orElseThrow();

        List<Message> sent = publisher.await(3);

        BookingOutcome cancelled = (BookingOutcome) sent.get(0).data();
        PayoutOutcome pending = (PayoutOutcome) sent.get(1).data();
        PayoutOutcome done = (PayoutOutcome) sent.get(2).data();
        assertThat(cancelled.bookingStatus()).isEqualTo("CANCELLED");
        assertThat(cancelled.cancelledBy()).isEqualTo("RECEPTIONIST");
        assertThat(cancelled.version()).isEqualTo(2);
        assertThat(sent.get(1).topic()).isEqualTo("payout.status");
        assertThat(pending.version()).isEqualTo(3);
        assertThat(pending.returnPayout().status()).isEqualTo("PENDING");
        assertThat(pending.returnPayout().amount()).isEqualTo(booking.paid);
        assertThat(done.version()).isEqualTo(4);
        assertThat(done.returnPayout().status()).isEqualTo("SUCCEEDED");
        assertThat(done.returnPayout().payoutRef()).startsWith("tr_fake_");
        assertThat(stock.roomsLeft(bookings.room(YARRA, YARRA_DOUBLE), D.plusDays(10), D.plusDays(12)))
                .isEqualTo(2);
    }

    @Test
    void afterTheCustomerCancelsThePayoutEndsWithTheNextVersion() throws Exception {
        modes.setPayout("fail");

        bookings.cancel(new CancelRequest("bkg_seed_b07", B7_ORDER, LIV, null));
        List<Message> sent = publisher.await(1);

        PayoutOutcome payout = (PayoutOutcome) sent.getFirst().data();
        assertThat(payout.version()).isEqualTo(4);   // the cancel reply was 3 (contract 7e)
        assertThat(payout.bookingRef()).isEqualTo("bkg_seed_b07");
        assertThat(payout.returnPayout().status()).isEqualTo("FAILED");
        assertThat(payout.returnPayout().failureReason()).isEqualTo("payout_failed: recipient_account_invalid");
    }

    @Test
    void aRefusalWithMoneyBackIsRejectedThenPaidBack() throws Exception {
        Quote quote = quote(1);
        CreateRequest late = new CreateRequest("order-4", quote.quoteId(), LIV, "STANDARD", GUEST, YARRA, YARRA_DOUBLE,
                1, 2, 0, D.plusDays(10), D.plusDays(12), new Payment("pi_4", quote.price().total(),
                        quote.expiresAt().plusSeconds(1)));

        assertThatThrownBy(() -> bookings.create(late)).isInstanceOf(PartnerFailure.class);
        List<Message> sent = publisher.await(3);

        BookingOutcome rejected = (BookingOutcome) sent.get(0).data();
        assertThat(rejected.bookingRef()).isNull();
        assertThat(rejected.bookingStatus()).isEqualTo("REJECTED");
        assertThat(rejected.rejectionReason()).isEqualTo("QUOTE_EXPIRED");
        assertThat(rejected.version()).isEqualTo(1);
        assertThat(((PayoutOutcome) sent.get(1).data()).version()).isEqualTo(2);
        assertThat(((PayoutOutcome) sent.get(2).data()).returnPayout().status()).isEqualTo("SUCCEEDED");
        assertThat(((PayoutOutcome) sent.get(2).data()).version()).isEqualTo(3);
    }

    @Test
    void aRefusalWhoseMoneyGoesBackByHandSendsNoPayout() throws Exception {
        modes.setCreateError("not-found");

        assertThatThrownBy(() -> bookings.create(create("order-5", 1))).isInstanceOf(PartnerFailure.class);
        Thread.sleep(100);

        assertThat(publisher.sent).hasSize(1);
        assertThat(((BookingOutcome) publisher.sent.getFirst().data()).rejectionReason()).isEqualTo("NOT_FOUND");
    }

    @Test
    void outOfOrderSendsThePayoutFirstAndThenTheOlderCancellation() throws Exception {
        Booking b7 = bookings.find("bkg_seed_b07").orElseThrow();

        outcomes.outOfOrder(b7);
        List<Message> sent = publisher.await(2);

        assertThat(sent.get(0).topic()).isEqualTo("payout.status");
        assertThat(((PayoutOutcome) sent.get(0).data()).version()).isEqualTo(4);
        assertThat(sent.get(1).topic()).isEqualTo("booking.outcome");
        assertThat(((BookingOutcome) sent.get(1).data()).version()).isEqualTo(3);
        assertThat(b7.status).isEqualTo("CANCELLED");
    }

    @Test
    void outOfOrderStopsWhenCpDoesNotRecordThePayout() throws Exception {
        publisher.ack = new Publisher.Ack(false, TestData.JSON.readTree("{\"code\":\"NOT_FOUND\"}"));

        outcomes.outOfOrder(bookings.find("bkg_seed_b07").orElseThrow());
        publisher.await(1);
        Thread.sleep(200);

        assertThat(publisher.sent).hasSize(1);
        assertThat(publisher.sent.getFirst().topic()).isEqualTo("payout.status");
    }

    @Test
    void aCustomerAndTheReceptionistCancellingAtOnceCancelOnce() throws Exception {
        modes.setReceptionist("manual");
        for (int i = 0; i < 20; i++) {
            LocalDate in = D.plusDays(5 + 2L * i);
            Fixtures.Room room = bookings.room(YARRA, YARRA_DOUBLE);
            int before = stock.roomsLeft(room, in, in.plusDays(2));
            // Two equal bookings: freeing the rooms twice would free the other one's too.
            Booking first = book("race-a-" + i, in);
            book("race-b-" + i, in);
            outcomes.confirm(first);
            java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            Thread customer = Thread.ofVirtual().start(() -> {
                await(go);
                bookings.cancel(new CancelRequest(first.bookingRef, first.cpOrderId, LIV, null));
            });
            Thread receptionist = Thread.ofVirtual().start(() -> {
                await(go);
                try {
                    outcomes.reject(first);
                } catch (IllegalStateException alreadyCancelled) {
                    // the customer was first
                }
            });
            go.countDown();
            customer.join();
            receptionist.join();

            assertThat(first.status).isEqualTo("CANCELLED");
            assertThat(stock.roomsLeft(room, in, in.plusDays(2))).as("run %d", i).isEqualTo(before - 1);
        }
    }

    private Booking book(String orderId, LocalDate in) {
        Quote quote = catalogue.quote(new QuoteRequest(LIV, "STANDARD", YARRA, YARRA_DOUBLE, 1, 2, 0, in,
                in.plusDays(2)));
        CreateRequest request = new CreateRequest(orderId, quote.quoteId(), LIV, "STANDARD", GUEST, YARRA, YARRA_DOUBLE,
                1, 2, 0, in, in.plusDays(2), new Payment("pi_" + orderId, quote.price().total(), TestData.NOW));
        return bookings.find(bookings.create(request).bookingRef()).orElseThrow();
    }

    private static void await(java.util.concurrent.CountDownLatch go) {
        try {
            go.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void anOldVersionRepeatsTheLastVersionUnderANewOutcomeId() throws Exception {
        bookings.create(create("order-6", 1));
        BookingOutcome confirmed = (BookingOutcome) publisher.await(1).getFirst().data();

        String id = outcomes.oldVersion("order-6", "booking").orElseThrow();

        BookingOutcome old = (BookingOutcome) publisher.sent.get(1).data();
        assertThat(id).isNotEqualTo(confirmed.outcomeId());
        assertThat(old.outcomeId()).isEqualTo(id);
        assertThat(old.version()).isEqualTo(confirmed.version());
        assertThat(outcomes.oldVersion("order-6", "payout")).isEmpty();
    }

    private Quote quote(int quantity) {
        return catalogue.quote(new QuoteRequest(LIV, "STANDARD", YARRA, YARRA_DOUBLE, quantity, 2, 0,
                D.plusDays(10), D.plusDays(12)));
    }

    private CreateRequest create(String orderId, int quantity) {
        Quote quote = quote(quantity);
        return new CreateRequest(orderId, quote.quoteId(), LIV, "STANDARD", GUEST, YARRA, YARRA_DOUBLE, quantity, 2,
                0, D.plusDays(10), D.plusDays(12), new Payment("pi_" + orderId, quote.price().total(),
                        TestData.NOW));
    }

    @SuppressWarnings("unused")
    private static Money usd(long cents) {
        return new Money(cents, "USD");
    }
}
