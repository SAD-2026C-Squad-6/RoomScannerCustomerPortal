package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.bookingpayment.PaymentTestBase;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingReplies;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Inventory;
import com.roomscanner.cp.shared.partner.PartnerClient.PaymentProof;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** A paid order is handed to Team 11 together with its payment, and what their answer does to it (#117 part 3). */
@ExtendWith(OutputCaptureExtension.class)
class BookingAnswersTest extends PaymentTestBase {

    private static final Instant PAID_AT = Instant.parse("2027-03-05T03:59:12Z");
    private static final Money TOTAL = new Money(12_600, "USD");

    @Autowired
    PaymentInternalApi payments;

    @Autowired
    PaymentResults results;

    @Autowired
    BookingReplies replies;

    @Autowired
    BookingReadInternalApi pages;

    @Test
    void aPaidOrderIsHandedOverWithEverythingTeam11Needs() {
        UUID message = savedMessage();
        partner.savedMessage = message;

        pay("pi_t_1");

        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM booking_order WHERE order_id = ?", order);
        assertThat(partner.bookings).containsExactly(new BookingRequest(order, (String) row.get("quote_id"), LIV,
                Tier.STANDARD, "Trần Thị Lan", (String) row.get("provider_id"), (String) row.get("room_id"),
                (int) row.get("quantity"), (int) row.get("adults"), (int) row.get("children"), date(row, "check_in"),
                date(row, "check_out"),
                new PaymentProof("pi_t_1", TOTAL, PAID_AT)));
        assertThat(state()).isEqualTo("SENT / SENT");
        assertThat(jdbc.queryForObject("SELECT request_id FROM booking_command WHERE order_id = ?", UUID.class, order))
                .isEqualTo(message);
        assertThat(shown()).isEqualTo("AWAITING_PP");
    }

    @Test
    void whenTheMessageCannotBeSavedThePaymentIsNotSavedEither() {
        partner.broken = true;

        assertThatThrownBy(() -> pay("pi_t_1")).hasMessageContaining("could not be saved");

        assertThat(jdbc.queryForObject("SELECT status FROM payment_attempt WHERE order_id = ?", String.class, order))
                .isEqualTo("PENDING");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
        assertThat(commands(order)).isZero();
    }

    @Test
    void anAcceptedBookingWaitsForTheReceptionist() {
        pay("pi_t_1");

        replies.accepted(order, answer("bkg_t_1", 1));

        assertThat(state()).isEqualTo("ACCEPTED / ACCEPTED");
        assertThat(mirror()).isEqualTo("bkg_t_1 PENDING_APPROVAL 1 pi_t_1");
        assertThat(jdbc.queryForObject("SELECT resolved_at IS NOT NULL AND response_snapshot ->> 'bookingRef' = 'bkg_t_1' "
                + "FROM booking_command WHERE order_id = ?", Boolean.class, order)).isTrue();
        assertThat(shown()).isEqualTo("PENDING_APPROVAL");
        assertThat(pages.order(LIV, order.toString()).bookingRef()).isEqualTo("bkg_t_1");
    }

    @ParameterizedTest
    @CsvSource({"INSUFFICIENT_AVAILABILITY, false", "AMOUNT_MISMATCH, false", "QUOTE_EXPIRED, false",
            "NOT_FOUND, true", "INVALID_REQUEST, true"})
    void aRefusedBookingShowsAsRejected(String code, boolean moneyByHand, CapturedOutput log) {
        pay("pi_t_1");

        replies.refused(order, code);

        assertThat(state()).isEqualTo("REJECTED / REJECTED " + code);
        assertThat(mirror()).isNull();
        assertThat(shown()).isEqualTo("REJECTED");
        assertThat(log.getOut().contains("by hand")).isEqualTo(moneyByHand);
    }

    @Test
    void noAnswerLeavesTheOrderOpenAndALateAnswerStillCounts(CapturedOutput log) {
        pay("pi_t_1");

        replies.unclear(order, "no answer");
        assertThat(state()).isEqualTo("UNKNOWN / UNKNOWN");
        assertThat(shown()).isEqualTo("AWAITING_PP");
        assertThat(log.getOut()).contains("ERROR").contains(order.toString());

        replies.accepted(order, answer("bkg_t_1", 1));
        assertThat(state()).isEqualTo("ACCEPTED / ACCEPTED");
    }

    @Test
    void aLateRefusalCountsToo() {
        pay("pi_t_1");
        replies.unclear(order, "no answer");
        replies.refused(order, "QUOTE_EXPIRED");
        assertThat(state()).isEqualTo("REJECTED / REJECTED QUOTE_EXPIRED");
    }

    @Test
    void theFirstRealAnswerStays() {
        pay("pi_t_1");
        replies.accepted(order, answer("bkg_t_1", 1));

        replies.accepted(order, answer("bkg_t_1", 1));
        replies.accepted(order, answer("bkg_t_2", 2));
        replies.refused(order, "QUOTE_EXPIRED");
        replies.unclear(order, "no answer");

        assertThat(state()).isEqualTo("ACCEPTED / ACCEPTED");
        assertThat(mirror()).isEqualTo("bkg_t_1 PENDING_APPROVAL 1 pi_t_1");
    }

    @Test
    void aRejectedOrderIsNotAcceptedLater() {
        pay("pi_t_1");
        replies.refused(order, "INSUFFICIENT_AVAILABILITY");

        replies.accepted(order, answer("bkg_t_1", 1));

        assertThat(state()).isEqualTo("REJECTED / REJECTED INSUFFICIENT_AVAILABILITY");
        assertThat(mirror()).isNull();
    }

    /** The first answer stays, but Team 11 may have booked twice, or hold a room for an order we show as refused. */
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"-, bkg_t_1, -, bkg_t_1, false", "-, bkg_t_1, -, bkg_t_2, true",
            "-, bkg_t_1, QUOTE_EXPIRED, -, true", "QUOTE_EXPIRED, -, -, bkg_t_1, true",
            "QUOTE_EXPIRED, -, QUOTE_EXPIRED, -, false"})
    void aSecondAnswerThatSaysSomethingElseIsReported(String refused, String booked, String thenRefused,
            String thenBooked, boolean reported, CapturedOutput log) {
        pay("pi_t_1");
        reply(refused, booked);
        String before = state();

        reply(thenRefused, thenBooked);

        assertThat(state()).isEqualTo(before);
        assertThat(log.getOut().lines().anyMatch(line -> line.contains("ERROR") && line.contains(order.toString())))
                .isEqualTo(reported);
    }

    @ParameterizedTest
    @ValueSource(strings = {"another order", "no order", "another payment", "no payment", "no number", "blank number",
            "number too long", "number with a tab", "version 0", "version 2", "version 99", "already confirmed", "no status", "no rooms",
            "too few rooms", "too many rooms"})
    void anAnswerThatDoesNotFitAcceptsNothing(String problem) {
        pay("pi_t_1");
        BookingConfirmation bad = switch (problem) {
            case "another order" -> new BookingConfirmation("bkg_t_1", UUID.randomUUID(), "PENDING_APPROVAL", "pi_t_1", 1, rooms());
            case "no order" -> new BookingConfirmation("bkg_t_1", null, "PENDING_APPROVAL", "pi_t_1", 1, rooms());
            case "another payment" -> new BookingConfirmation("bkg_t_1", order, "PENDING_APPROVAL", "pi_other", 1, rooms());
            case "no payment" -> new BookingConfirmation("bkg_t_1", order, "PENDING_APPROVAL", null, 1, rooms());
            case "no number" -> answer(null, 1);
            case "blank number" -> answer(" ", 1);
            case "number too long" -> answer("🏨".repeat(65), 1);
            case "number with a tab" -> answer("bkg\tt_1", 1);
            case "version 0" -> answer("bkg_t_1", 0);
            case "version 2" -> answer("bkg_t_1", 2);
            case "version 99" -> answer("bkg_t_1", 99);
            case "already confirmed" -> new BookingConfirmation("bkg_t_1", order, "CONFIRMED", "pi_t_1", 1, rooms());
            case "no status" -> new BookingConfirmation("bkg_t_1", order, null, "pi_t_1", 1, rooms());
            case "no rooms" -> reserved(null);
            case "too few rooms" -> reserved(new Inventory(rooms().reserved() - 1));
            case "too many rooms" -> reserved(new Inventory(rooms().reserved() + 1));
            default -> throw new AssertionError(problem);
        };

        replies.accepted(order, bad);

        assertThat(state()).isEqualTo("UNKNOWN / UNKNOWN");
        assertThat(mirror()).isNull();
        replies.accepted(order, answer("🏨".repeat(64), 1));
        assertThat(state()).as("a good answer afterwards").isEqualTo("ACCEPTED / ACCEPTED");
        assertThat(mirror()).as("so a later outcome with version 2 is newer").endsWith(" PENDING_APPROVAL 1 pi_t_1");
    }

    @Test
    void aBookingNumberOfAnotherOrderIsNotAccepted() {
        String taken = jdbc.queryForObject("SELECT booking_ref FROM booking_mirror ORDER BY booking_ref LIMIT 1",
                String.class);
        pay("pi_t_1");

        replies.accepted(order, answer(taken, 1));

        assertThat(state()).isEqualTo("UNKNOWN / UNKNOWN");
        assertThat(mirror()).isNull();
    }

    @Test
    void anErrorCodeWeDoNotKnowIsNotARefusal() {
        pay("pi_t_1");
        replies.refused(order, "INTERNAL_ERROR");
        assertThat(state()).isEqualTo("UNKNOWN / UNKNOWN");
    }

    @Test
    void anAnswerForAnOrderWeDoNotHaveOrDidNotSendChangesNothing() {
        assertThatCode(() -> replies.accepted(UUID.randomUUID(), answer("bkg_t_1", 1))).doesNotThrowAnyException();
        replies.accepted(order, answer("bkg_t_1", 1)); // still a draft: nobody paid
        replies.unclear(order, "no answer");
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
        assertThat(mirror()).isNull();
    }

    @Test
    void twoAnswersAtOnceMakeOneBooking() throws Exception {
        pay("pi_t_1");
        CyclicBarrier start = new CyclicBarrier(2);
        Callable<Void> accept = () -> {
            start.await();
            replies.accepted(order, answer("bkg_t_1", 1));
            return null;
        };
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            Future<Void> one = threads.submit(accept);
            Future<Void> two = threads.submit(accept);
            one.get();
            two.get();
        }
        assertThat(state()).isEqualTo("ACCEPTED / ACCEPTED");
        assertThat(mirror()).isEqualTo("bkg_t_1 PENDING_APPROVAL 1 pi_t_1");
    }

    private void pay(String ref) {
        UUID key = UUID.randomUUID();
        payments.payOrder(LIV, order.toString(), key);
        results.paid(jdbc.queryForObject("SELECT payment_id FROM payment_attempt WHERE idempotency_key = ?",
                UUID.class, key), ref, TOTAL, PAID_AT);
    }

    private void reply(String refusalCode, String bookingRef) {
        if (refusalCode != null) {
            replies.refused(order, refusalCode);
        } else {
            replies.accepted(order, answer(bookingRef, 1));
        }
    }

    private BookingConfirmation answer(String bookingRef, long version) {
        return new BookingConfirmation(bookingRef, order, "PENDING_APPROVAL", "pi_t_1", version, rooms());
    }

    private BookingConfirmation reserved(Inventory rooms) {
        return new BookingConfirmation("bkg_t_1", order, "PENDING_APPROVAL", "pi_t_1", 1, rooms);
    }

    /** As many rooms as the customer paid for. */
    private Inventory rooms() {
        return new Inventory(jdbc.queryForObject("SELECT quantity FROM booking_order WHERE order_id = ?", Integer.class,
                order));
    }

    /** The order's status, then its command's status and error code. */
    private String state() {
        return jdbc.queryForObject("SELECT o.status || ' / ' || concat_ws(' ', c.status, c.failure_code) "
                + "FROM booking_order o JOIN booking_command c USING (order_id) WHERE o.order_id = ?", String.class, order);
    }

    private String mirror() {
        return jdbc.queryForList("SELECT concat_ws(' ', booking_ref, booking_status, partner_version, "
                + "original_payment_ref) FROM booking_mirror WHERE order_id = ?", String.class, order)
                .stream().findFirst().orElse(null);
    }

    private String shown() {
        return pages.order(LIV, order.toString()).status();
    }

    private UUID savedMessage() {
        return jdbc.queryForObject("""
                INSERT INTO kafka_request (topic, reply_topic, operation, aggregate_type, aggregate_key, payload)
                VALUES ('t', 'r', 'booking.create', 'BOOKING_ORDER', 'k', '{}') RETURNING request_id""", UUID.class);
    }

    private static LocalDate date(Map<String, Object> row, String column) {
        return ((java.sql.Date) row.get(column)).toLocalDate();
    }
}
