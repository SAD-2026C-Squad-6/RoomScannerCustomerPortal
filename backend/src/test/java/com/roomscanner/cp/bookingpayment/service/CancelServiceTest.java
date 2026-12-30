package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.bookingpayment.PaymentTestBase;
import com.roomscanner.cp.bookingpayment.dto.CancelOrderResponse;
import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes;
import com.roomscanner.cp.shared.partner.BookingOutcomes.BookingOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.PayoutOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import com.roomscanner.cp.shared.partner.BookingReplies;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Inventory;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** The customer cancels, and what Team 11's answer does to the request (#120, contract 7d and 7h). */
@ExtendWith(OutputCaptureExtension.class)
class CancelServiceTest extends PaymentTestBase {

    private static final UUID SOMEBODY_ELSE = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final Instant AT = Instant.parse("2027-03-20T02:10:00Z");
    private static final Money TOTAL = new Money(12_600, "USD");
    private static final ReturnPayout ON_ITS_WAY = new ReturnPayout(null, "PENDING", TOTAL, null);

    @Autowired CancelInternalApi cancels;
    @Autowired BookingReplies replies;
    @Autowired BookingOutcomes outcomes;
    @Autowired BookingCommandRepository commands;
    @Autowired PaymentInternalApi payments;
    @Autowired PaymentResults results;
    @Autowired BookingReadInternalApi pages;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void theRequestIsHandedOverAndTheBookingKeepsItsStatus() {
        booked();
        UUID message = jdbc.queryForObject("""
                INSERT INTO kafka_request (topic, reply_topic, operation, aggregate_type, aggregate_key, payload)
                VALUES ('t', 'r', 'booking.cancel', 'BOOKING_ORDER', 'k', '{}') RETURNING request_id""", UUID.class);
        partner.savedMessage = message;

        assertThat(cancels.cancel(LIV, order.toString(), "  Change of plans "))
                .isEqualTo(new CancelOrderResponse(order, "bkg_t_1", "REQUESTED"));

        assertThat(partner.cancels).containsExactly(new CancelRequest("bkg_t_1", order, LIV, "Change of plans"));
        assertThat(cancelCommands()).containsExactly("SENT");
        assertThat(jdbc.queryForObject("SELECT request_id FROM booking_command WHERE order_id = ? AND kind = 'CANCEL'",
                UUID.class, order)).isEqualTo(message);
        assertThat(shown()).isEqualTo("PENDING_APPROVAL REQUESTED");
        assertThat(notices()).isEmpty();
    }

    @Test
    void aConfirmedBookingCanBeCancelledTooAndTheReasonIsOptional() {
        booked();
        give(outcome(2, "CONFIRMED", null));
        cancels.cancel(LIV, order.toString(), " ");
        assertThat(partner.cancels.getFirst().reason()).isNull();
        assertThat(shown()).isEqualTo("CONFIRMED REQUESTED");
    }

    @Test
    void onlyTheirOwnOrder() {
        booked();
        assertRefused("ORDER_NOT_FOUND", SOMEBODY_ELSE, order.toString());
        assertRefused("ORDER_NOT_FOUND", LIV, UUID.randomUUID().toString());
        assertRefused("ORDER_NOT_FOUND", LIV, "not-a-uuid");
        assertNothingAsked();
    }

    @ParameterizedTest
    @ValueSource(strings = {"not paid", "no answer yet", "answer lost", "refused", "cancelled", "asked already"})
    void onlyABookingThatIsOpen(String state) {
        switch (state) {
            case "not paid" -> { }
            case "no answer yet" -> pay();
            case "answer lost" -> {
                pay();
                replies.unclear(order, "no answer");
            }
            case "refused" -> {
                pay();
                replies.refused(order, "QUOTE_EXPIRED");
            }
            case "cancelled" -> {
                booked();
                give(outcome(2, "CANCELLED", "RECEPTIONIST"));
            }
            case "asked already" -> {
                booked();
                cancels.cancel(LIV, order.toString(), null);
                partner.cancels.clear();
            }
            default -> throw new AssertionError(state);
        }
        int before = cancelCommands().size();

        assertRefused("NOT_CANCELLABLE", LIV, order.toString());

        assertThat(partner.cancels).isEmpty();
        assertThat(cancelCommands()).hasSize(before);
    }

    /** Review Focus 5: the property's date decides, whether its day starts before or after ours. */
    @ParameterizedTest
    @ValueSource(strings = {"Australia/Sydney", "Asia/Ho_Chi_Minh", "America/New_York"})
    void theFirstDayAtThePropertyClosesTheWindow(String zone) {
        booked();
        LocalDate checkIn = LocalDate.of(2027, 6, 10);
        jdbc.update("UPDATE booking_order SET check_in = ?, check_out = ?, property_time_zone = ? WHERE order_id = ?",
                checkIn, checkIn.plusDays(2), zone, order);
        Instant firstDay = checkIn.atStartOfDay(ZoneId.of(zone)).toInstant();

        assertThatExceptionOfType(ApiException.class).isThrownBy(() -> cancelAt(firstDay))
                .satisfies(e -> assertThat(e.code()).isEqualTo("CANCELLATION_WINDOW_CLOSED"));
        assertNothingAsked();

        assertThat(cancelAt(firstDay.minusSeconds(1)).cancellationStatus()).isEqualTo("REQUESTED");
    }

    /** Review Focus 4: a double click. */
    @Test
    void twoClicksAtOnceMakeOneRequest() throws Exception {
        booked();
        CyclicBarrier start = new CyclicBarrier(2);
        Callable<String> click = () -> {
            start.await();
            try {
                return cancels.cancel(LIV, order.toString(), null).cancellationStatus();
            } catch (ApiException e) {
                return e.code();
            }
        };
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            var one = threads.submit(click);
            var two = threads.submit(click);
            assertThat(List.of(one.get(), two.get())).containsExactlyInAnyOrder("REQUESTED", "NOT_CANCELLABLE");
        }
        assertThat(partner.cancels).hasSize(1);
        assertThat(cancelCommands()).containsExactly("SENT");
    }

    @Test
    void whenTheMessageCannotBeSavedNothingIsAsked() {
        booked();
        partner.broken = true;
        assertThatThrownBy(() -> cancels.cancel(LIV, order.toString(), null)).hasMessageContaining("could not be saved");
        assertNothingAsked();
    }

    @Test
    void cancelledByTeam11() {
        asked();

        replies.cancelled(order, answer(2, ON_ITS_WAY));

        assertThat(shown()).isEqualTo("CANCELLED null");
        assertThat(cancelCommands()).containsExactly("ACCEPTED done");
        assertThat(jdbc.queryForObject("SELECT concat(booking_status, ' ', cancelled_by, ' v', partner_version, ' ', "
                + "cancelled_at = '2027-03-20T02:10:00Z') FROM booking_mirror WHERE order_id = ?", String.class, order))
                .isEqualTo("CANCELLED CUSTOMER v2 t");
        assertThat(pages.order(LIV, order.toString()).returnPayoutStatus()).isEqualTo("PENDING");
        assertThat(notices()).containsExactly("Your booking was cancelled / CANCELLED PENDING -");
    }

    /** The answer can already say that the bank refused: one notice says both. */
    @Test
    void cancelledButTheMoneyDidNotGoOut() {
        asked();
        ReturnPayout failed = new ReturnPayout("po_t_1", "FAILED", TOTAL, "payout_failed: recipient_account_invalid");

        replies.cancelled(order, answer(2, failed));
        give(new PayoutOutcome("out_t_1", "bkg_t_1", order, 3, "pi_t_1", failed, AT)); // the same news again, by itself

        assertThat(pages.order(LIV, order.toString()).returnPayoutStatus()).isEqualTo("FAILED");
        assertThat(notices()).containsExactly("Your booking was cancelled / CANCELLED FAILED -");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void theAnswerAndTheNewsSayTheSameAndTheCustomerHearsItOnce(boolean answerFirst) {
        asked();
        if (answerFirst) {
            replies.cancelled(order, answer(2, ON_ITS_WAY));
            give(outcome(3, "CANCELLED", "CUSTOMER"));
        } else {
            give(outcome(2, "CANCELLED", "CUSTOMER"));
            replies.cancelled(order, answer(2, ON_ITS_WAY));
        }
        assertThat(notices()).containsExactly("Your booking was cancelled / CANCELLED PENDING -");
        assertThat(cancelCommands()).containsExactly("ACCEPTED done");
        assertThat(pages.order(LIV, order.toString()).returnPayoutStatus()).isEqualTo("PENDING");
    }

    /** Then the cancellation was told already, so this is news. Both may have the version of the same change. */
    @ParameterizedTest
    @ValueSource(ints = {2, 3})
    void moneyThatFailedIsToldWhenTheCancellationWasKnown(int version) {
        asked();
        give(outcome(2, "CANCELLED", "CUSTOMER"));
        replies.cancelled(order, answer(version, new ReturnPayout(null, "FAILED", TOTAL, "bank_error")));
        assertThat(notices()).containsExactlyInAnyOrder("Your booking was cancelled / CANCELLED PENDING -",
                "We could not return your money / CANCELLED FAILED -");
    }

    @ParameterizedTest
    @CsvSource({"CANCELLATION_CLOSED, false", "NOT_FOUND, true", "INVALID_REQUEST, true"})
    void refusedByTeam11(String code, boolean weMustLook, CapturedOutput log) {
        booked();
        give(outcome(2, "CONFIRMED", null));
        cancels.cancel(LIV, order.toString(), null);

        replies.cancelRefused(order, code);

        assertThat(shown()).isEqualTo("CONFIRMED REJECTED");
        assertThat(cancelCommands()).containsExactly("REJECTED " + code + " done");
        assertThat(notices()).contains("Your booking was not cancelled / CONFIRMED - REJECTED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification JOIN booking_command c ON dedupe_key = "
                        + "customer_id || ':IN_APP:CANCEL_REFUSED:' || c.command_id WHERE c.order_id = ?", Integer.class, order))
                .isEqualTo(1);
        assertThat(errorsAboutTheOrder(log)).isEqualTo(weMustLook ? 1 : 0);
    }

    @Test
    void afterARefusalTheCustomerMayAskAgain() {
        asked();
        replies.cancelRefused(order, "CANCELLATION_CLOSED");

        cancels.cancel(LIV, order.toString(), null);
        assertThat(shown()).isEqualTo("PENDING_APPROVAL REQUESTED");
        replies.cancelled(order, answer(2, ON_ITS_WAY));

        assertThat(shown()).isEqualTo("CANCELLED null");
        assertThat(cancelCommands()).containsExactlyInAnyOrder("REJECTED CANCELLATION_CLOSED done", "ACCEPTED done");
    }

    /** D4: the provider was faster. The booking is cancelled, so nothing was refused. */
    @Test
    void aRefusalAfterTheProviderCancelledSaysNothing(CapturedOutput log) {
        asked();
        give(outcome(2, "CANCELLED", "RECEPTIONIST"));

        replies.cancelRefused(order, "NOT_FOUND");

        assertThat(shown()).isEqualTo("CANCELLED null");
        assertThat(notices()).containsExactly("Your booking was cancelled / CANCELLED PENDING -");
        assertThat(errorsAboutTheOrder(log)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"no answer", "a new code"})
    void withoutAClearAnswerTheRequestStaysOpenAndALateAnswerCounts(String problem, CapturedOutput log) {
        asked();
        if ("no answer".equals(problem)) {
            replies.cancelUnclear(order, "no answer from PP");
        } else {
            replies.cancelRefused(order, "INTERNAL_ERROR");
        }

        assertThat(shown()).isEqualTo("PENDING_APPROVAL REQUESTED");
        assertThat(cancelCommands()).containsExactly("UNKNOWN");
        assertThat(errorsAboutTheOrder(log)).isEqualTo(1);
        assertRefused("NOT_CANCELLABLE", LIV, order.toString());

        replies.cancelled(order, answer(2, ON_ITS_WAY));
        assertThat(shown()).isEqualTo("CANCELLED null");
    }

    @ParameterizedTest
    @ValueSource(strings = {"another number", "another payment", "not cancelled", "by a robot", "no time", "version 0",
            "in the year 300000", "older than ours", "payout in another currency", "payout returned without ref",
            "payout with an empty ref", "payout pending with a reason"})
    void anAnswerThatDoesNotFitCancelsNothing(String problem, CapturedOutput log) {
        booked();
        give(outcome(2, "CONFIRMED", null));
        cancels.cancel(LIV, order.toString(), null);
        CancelConfirmation bad = switch (problem) {
            case "another number" -> answer("bkg_t_2", "CANCELLED", "CUSTOMER", AT, "pi_t_1", 3, ON_ITS_WAY);
            case "another payment" -> answer("bkg_t_1", "CANCELLED", "CUSTOMER", AT, "pi_other", 3, ON_ITS_WAY);
            case "not cancelled" -> answer("bkg_t_1", "CONFIRMED", "CUSTOMER", AT, "pi_t_1", 3, ON_ITS_WAY);
            case "by a robot" -> answer("bkg_t_1", "CANCELLED", "ROBOT", AT, "pi_t_1", 3, ON_ITS_WAY);
            case "no time" -> answer("bkg_t_1", "CANCELLED", "CUSTOMER", null, "pi_t_1", 3, ON_ITS_WAY);
            case "in the year 300000" -> answer("bkg_t_1", "CANCELLED", "CUSTOMER",
                    Instant.parse("+300000-01-01T00:00:00Z"), "pi_t_1", 3, ON_ITS_WAY);
            case "version 0" -> answer(0, ON_ITS_WAY);
            case "older than ours" -> answer(2, ON_ITS_WAY);
            case "payout in another currency" ->
                    answer(3, new ReturnPayout(null, "PENDING", new Money(12_600, "VND"), null));
            case "payout returned without ref" -> answer(3, new ReturnPayout(null, "SUCCEEDED", TOTAL, null));
            case "payout with an empty ref" -> answer(3, new ReturnPayout("", "PENDING", TOTAL, null));
            case "payout pending with a reason" -> answer(3, new ReturnPayout(null, "PENDING", TOTAL, "bank_error"));
            default -> throw new AssertionError(problem);
        };

        replies.cancelled(order, bad);

        assertThat(shown()).isEqualTo("CONFIRMED REQUESTED");
        assertThat(cancelCommands()).containsExactly("UNKNOWN");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM return_payout JOIN payment_attempt USING (payment_id) "
                + "WHERE order_id = ?", Integer.class, order)).isZero();
        assertThat(errorsAboutTheOrder(log)).isEqualTo(1);
    }

    /** 7d always says what happens to the money. Without it the request stays open, so the complete answer counts. */
    @Test
    void anAnswerWithoutThePayoutCancelsNothingUntilTheCompleteOneComes(CapturedOutput log) {
        asked();
        replies.cancelled(order, answer(2, null));
        assertThat(shown()).isEqualTo("PENDING_APPROVAL REQUESTED");
        assertThat(cancelCommands()).containsExactly("UNKNOWN");
        assertThat(errorsAboutTheOrder(log)).isEqualTo(1);

        replies.cancelled(order, answer(2, new ReturnPayout(null, "FAILED", TOTAL, "bank_error")));
        assertThat(shown()).isEqualTo("CANCELLED null");
        assertThat(cancelCommands()).containsExactly("ACCEPTED done");
        assertThat(pages.order(LIV, order.toString()).returnPayoutStatus()).isEqualTo("FAILED");
        assertThat(notices()).containsExactly("Your booking was cancelled / CANCELLED FAILED -");
    }

    /** A failed payout says why (7d). Once saved without a reason, the corrected answer would be ignored. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void anAnswerWithAFailedPayoutAndNoReasonCancelsNothingUntilItIsCorrected(String reason, CapturedOutput log) {
        asked();
        replies.cancelled(order, answer(2, new ReturnPayout(null, "FAILED", TOTAL, reason)));
        assertThat(shown()).isEqualTo("PENDING_APPROVAL REQUESTED");
        assertThat(cancelCommands()).containsExactly("UNKNOWN");
        assertThat(notices()).isEmpty();
        assertThat(errorsAboutTheOrder(log)).isEqualTo(1);

        replies.cancelled(order, answer(2, new ReturnPayout(null, "FAILED", TOTAL, "bank_error")));
        assertThat(shown()).isEqualTo("CANCELLED null");
        assertThat(cancelCommands()).containsExactly("ACCEPTED done");
        assertThat(jdbc.queryForObject("SELECT concat(r.status, ' ', r.failure_reason) FROM return_payout r "
                + "JOIN payment_attempt USING (payment_id) WHERE order_id = ?", String.class, order))
                .isEqualTo("FAILED bank_error");
        assertThat(notices()).containsExactly("Your booking was cancelled / CANCELLED FAILED -");
    }

    @Test
    void answersNobodyAskedForChangeNothing() {
        assertThatCode(() -> {
            replies.cancelled(UUID.randomUUID(), answer(2, ON_ITS_WAY));
            replies.cancelRefused(UUID.randomUUID(), "NOT_FOUND");
            replies.cancelUnclear(UUID.randomUUID(), "no answer");
        }).doesNotThrowAnyException();
        booked();
        replies.cancelRefused(order, "CANCELLATION_CLOSED");
        replies.cancelUnclear(order, "no answer");
        assertThat(cancelCommands()).isEmpty();
        assertThat(notices()).isEmpty();
    }

    private void pay() {
        UUID key = UUID.randomUUID();
        payments.payOrder(LIV, order.toString(), key);
        results.paid(jdbc.queryForObject("SELECT payment_id FROM payment_attempt WHERE idempotency_key = ?",
                UUID.class, key), "pi_t_1", TOTAL, Instant.parse("2027-03-05T03:59:12Z"));
    }

    private void booked() {
        pay();
        replies.accepted(order, new BookingConfirmation("bkg_t_1", order, "PENDING_APPROVAL", "pi_t_1", 1,
                new Inventory(1)));
    }

    private void asked() {
        booked();
        cancels.cancel(LIV, order.toString(), null);
    }

    private CancelOrderResponse cancelAt(Instant now) {
        CancelService service = new CancelService(commands, partner, Clock.fixed(now, ZoneOffset.UTC));
        return new TransactionTemplate(transactions).execute(open -> service.cancel(LIV, order.toString(), null));
    }

    private void give(BookingOutcome news) {
        new TransactionTemplate(transactions).executeWithoutResult(open -> outcomes.booking(news));
    }

    private void give(PayoutOutcome news) {
        new TransactionTemplate(transactions).executeWithoutResult(open -> outcomes.payout(news));
    }

    private BookingOutcome outcome(long version, String status, String cancelledBy) {
        return new BookingOutcome("out_" + UUID.randomUUID(), "bkg_t_1", order, version, status, cancelledBy, null,
                "pi_t_1", AT);
    }

    private static CancelConfirmation answer(long version, ReturnPayout payout) {
        return answer("bkg_t_1", "CANCELLED", "CUSTOMER", AT, "pi_t_1", version, payout);
    }

    private static CancelConfirmation answer(String ref, String status, String by, Instant at, String payment,
            long version, ReturnPayout payout) {
        return new CancelConfirmation(ref, status, by, at, payment, version, payout);
    }

    private void assertRefused(String code, UUID customer, String orderId) {
        assertThatExceptionOfType(ApiException.class).isThrownBy(() -> cancels.cancel(customer, orderId, null))
                .satisfies(e -> assertThat(e.code()).isEqualTo(code));
    }

    private void assertNothingAsked() {
        assertThat(partner.cancels).isEmpty();
        assertThat(cancelCommands()).isEmpty();
    }

    private String shown() {
        var page = pages.order(LIV, order.toString());
        return page.status() + " " + page.cancellationStatus();
    }

    private List<String> cancelCommands() {
        return jdbc.queryForList("SELECT concat_ws(' ', status, failure_code, CASE WHEN resolved_at IS NOT NULL "
                + "THEN 'done' END) FROM booking_command WHERE order_id = ? AND kind = 'CANCEL'", String.class, order);
    }

    /** The inbox: title, then the booking status, the money and the cancellation it shows. */
    private List<String> notices() {
        return jdbc.queryForList("""
                SELECT concat(content_snapshot ->> 'title', ' / ', content_snapshot -> 'booking' ->> 'bookingStatus', ' ',
                              COALESCE(content_snapshot -> 'booking' ->> 'returnPayoutStatus', '-'), ' ',
                              COALESCE(content_snapshot -> 'booking' ->> 'cancellationStatus', '-'))
                  FROM notification WHERE order_id = ? AND channel = 'IN_APP'""", String.class, order);
    }

    private long errorsAboutTheOrder(CapturedOutput log) {
        return log.getOut().lines().filter(line -> line.contains(" ERROR ") && line.contains(order.toString())).count();
    }
}
