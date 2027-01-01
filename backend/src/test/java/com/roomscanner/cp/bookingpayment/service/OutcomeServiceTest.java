package com.roomscanner.cp.bookingpayment.service;

import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.bookingpayment.PaymentTestBase;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes;
import com.roomscanner.cp.shared.partner.BookingOutcomes.BookingOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.PayoutOutcome;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import com.roomscanner.cp.shared.partner.BookingReplies;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.Inventory;
import com.roomscanner.cp.shared.partner.UnfitOutcomeException;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** What Team 11's news does to a paid order, and what the customer is told (#120, contract 7e). */
@ExtendWith(OutputCaptureExtension.class)
class OutcomeServiceTest extends PaymentTestBase {

    private static final Instant AT = Instant.parse("2027-03-05T06:30:00Z");
    private static final Money TOTAL = new Money(12_600, "USD");
    private static final String REF = "bkg_t_1";
    private static final String PAID_WITH = "pi_t_1";

    @Autowired BookingOutcomes outcomes;
    @Autowired BookingReplies replies;
    @Autowired PaymentInternalApi payments;
    @Autowired PaymentResults results;
    @Autowired BookingReadInternalApi pages;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void aConfirmedBookingShowsAndTheCustomerGetsANoticeAndAnEmail() {
        booked();

        assertThat(give(confirmed(2))).isTrue();

        assertThat(shown()).isEqualTo("CONFIRMED -");
        assertThat(booking()).isEqualTo("bkg_t_1 CONFIRMED v2");
        assertThat(jdbc.queryForObject("SELECT confirmed_at = ? FROM booking_mirror WHERE order_id = ?", Boolean.class,
                utc(AT), order)).isTrue();
        assertThat(notices()).containsExactlyInAnyOrder(
                "EMAIL Your booking is confirmed / bkg_t_1 CONFIRMED -",
                "IN_APP Your booking is confirmed / bkg_t_1 CONFIRMED -");
        assertThat(jdbc.queryForObject("""
                SELECT content_snapshot -> 'email' = jsonb_build_object('hotelName', room_snapshot ->> 'providerName',
                       'roomName', room_snapshot ->> 'roomName', 'checkIn', check_in, 'checkOut', check_out,
                       'quantity', quantity::text, 'total', '126.00 USD', 'bookingRef', 'bkg_t_1')
                  FROM notification JOIN booking_order USING (order_id) WHERE order_id = ? AND channel = 'EMAIL'
                """, Boolean.class, order)).isTrue();
    }

    @Test
    void aBookingTheProviderCancelsShowsWhoAndWhenAndThatTheMoneyComesBack() {
        booked();
        give(confirmed(2));

        give(cancelled(3));

        assertThat(shown()).isEqualTo("CANCELLED -");
        assertThat(booking()).isEqualTo("bkg_t_1 CANCELLED v3");
        assertThat(jdbc.queryForObject("SELECT cancelled_by = 'RECEPTIONIST' AND cancelled_at = ? FROM booking_mirror "
                + "WHERE order_id = ?", Boolean.class, utc(AT), order)).isTrue();
        assertThat(notices()).contains("IN_APP Your booking was cancelled / bkg_t_1 CANCELLED PENDING");
        assertThat(texts()).anyMatch(text -> text.contains("Your money is on its way back."));
    }

    /** The customer wanted it cancelled, and it is: the request is done, not refused (D4). */
    @Test
    void aCancellationByTheProviderClosesTheCustomersOwnRequest() {
        booked();
        jdbc.update("INSERT INTO booking_command (order_id, kind, status) VALUES (?, 'CANCEL', 'SENT')", order);

        give(cancelled(2));

        assertThat(jdbc.queryForObject("SELECT status || ' ' || (resolved_at IS NOT NULL) FROM booking_command "
                + "WHERE order_id = ? AND kind = 'CANCEL'", String.class, order)).isEqualTo("ACCEPTED true");
        assertThat(pages.order(LIV, order.toString()).cancellationStatus()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"INSUFFICIENT_AVAILABILITY, true", "AMOUNT_MISMATCH, true", "QUOTE_EXPIRED, true",
            "NOT_FOUND, false", "INVALID_REQUEST, false"})
    void aRefusedOrderIsToldOnceAlsoWhenTheAnswerCameFirst(String reason, boolean moneyComesByItself) {
        pay();
        replies.refused(order, reason);
        assertThat(notices()).as("the answer alone says nothing to the customer").isEmpty();

        give(rejected(1, reason));
        give(rejected(3, reason));

        assertThat(shown()).isEqualTo("REJECTED -");
        assertThat(notices()).containsExactly(
                "IN_APP Your booking was not accepted / - REJECTED " + (moneyComesByItself ? "PENDING" : "-"));
        assertThat(texts().getFirst().contains("on its way back")).isEqualTo(moneyComesByItself);
    }

    @Test
    void aRefusalBeforeTheAnswerRefusesTheOrder() {
        pay();

        give(rejected(1, "QUOTE_EXPIRED"));

        assertThat(shown()).isEqualTo("REJECTED -");
        assertThat(command()).isEqualTo("REJECTED QUOTE_EXPIRED");
        replies.refused(order, "QUOTE_EXPIRED"); // the answer, a moment later
        assertThat(command()).isEqualTo("REJECTED QUOTE_EXPIRED");
        assertThat(notices()).hasSize(1);
    }

    @Test
    void theMoneyComesBack() {
        booked();
        give(cancelled(2));

        give(payout(3, null, "PENDING", null));
        assertThat(shown()).isEqualTo("CANCELLED PENDING");
        assertThat(notices()).as("on its way: the cancellation said so already").hasSize(1);

        give(payout(4, "po_t_1", "SUCCEEDED", null));
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
        assertThat(payouts()).containsExactly("bkg_t_1 po_t_1 SUCCEEDED - v4");
        assertThat(notices()).contains("IN_APP Your money has been returned / bkg_t_1 CANCELLED SUCCEEDED");
        assertThat(texts()).anyMatch(text -> text.contains("126.00 USD"));
    }

    @Test
    void theNoticeNamesTheAmountThatReallyCameBack() {
        booked();
        give(new PayoutOutcome(id(), REF, order, 3, PAID_WITH,
                new ReturnPayout("po_t_1", "SUCCEEDED", new Money(10_000, "USD"), null), AT));
        assertThat(texts()).singleElement().satisfies(text -> assertThat(text).contains("100.00 USD"));
    }

    @Test
    void aFailedPayoutStaysInTheHistoryWhenANewOneStarts() {
        booked();
        give(cancelled(2));
        give(payout(3, null, "FAILED", "payout_failed: recipient_account_invalid"));
        assertThat(shown()).isEqualTo("CANCELLED FAILED");
        assertThat(notices()).contains("IN_APP We could not return your money / bkg_t_1 CANCELLED FAILED");

        give(payout(4, null, "PENDING", null));
        give(payout(5, "po_t_2", "SUCCEEDED", null));

        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
        assertThat(payouts()).containsExactly("bkg_t_1 - FAILED payout_failed: recipient_account_invalid v3",
                "bkg_t_1 po_t_2 SUCCEEDED - v5");
    }

    /** The provider tries the same payout again: one payout, so one row. */
    @Test
    void theSamePayoutTriedAgainStaysOneRow() {
        booked();
        give(payout(3, "po_t_1", "FAILED", "bank_error"));
        give(payout(4, "po_t_1", "SUCCEEDED", null));
        assertThat(payouts()).containsExactly("bkg_t_1 po_t_1 SUCCEEDED - v4");
    }

    /** A transfer is known by its number (7d). While one is on its way, news with another number can't be about it. */
    @ParameterizedTest
    @CsvSource({"PENDING,", "SUCCEEDED,", "FAILED, bank_error"})
    void aSecondTransferIsSetAsideWhileTheFirstIsOnItsWay(String status, String failure) {
        booked();
        give(cancelled(2));
        give(payout(3, "tr_A", "PENDING", null));
        List<String> told = notices();

        assertUnfit("returnPayout.payoutRef", payout(4, "tr_B", status, failure));

        assertThat(payouts()).containsExactly("bkg_t_1 tr_A PENDING - v3");
        assertThat(notices()).as("nobody hears about the second one").isEqualTo(told);

        give(payout(5, "tr_A", "SUCCEEDED", null));
        assertThat(payouts()).containsExactly("bkg_t_1 tr_A SUCCEEDED - v5");
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
    }

    @Test
    void aSecondTransferThatWaitedForTheBookingIsSetAsideToo(CapturedOutput log) {
        pay();
        give(payout(3, "tr_A", "PENDING", null));
        PayoutOutcome second = payout(4, "tr_B", "SUCCEEDED", null);
        give(second);

        give(cancelled(2)); // names the booking, so both are looked at now

        assertThat(payouts()).containsExactly("bkg_t_1 tr_A PENDING - v3");
        assertThat(waiting()).containsExactly("PROCESSED v3", "QUARANTINED v4");
        assertThat(notices()).noneMatch(notice -> notice.contains("Your money has been returned"));
        assertThat(log.getOut().lines()).anyMatch(line -> line.contains(" ERROR ") && line.contains(second.outcomeId()));
    }

    /** Null means "no transfer yet" (7d). Saved as a number, an empty text would make the real one look like a second transfer. */
    @ParameterizedTest
    @CsvSource(textBlock = """
            '',       PENDING,
            '  ',     PENDING,
            'tr_A\n', PENDING,
            '',       FAILED, bank_error
            """)
    void anEmptyTransferNumberIsRefusedAndTheRealOneStillCounts(String empty, String status, String failure) {
        booked();
        give(cancelled(2));
        List<String> told = notices();

        assertUnfit("returnPayout.payoutRef", payout(3, empty, status, failure));

        assertThat(payouts()).isEmpty();
        assertThat(notices()).isEqualTo(told);
        give(payout(4, null, "PENDING", null));
        give(payout(5, "tr_A", "SUCCEEDED", null));
        assertThat(payouts()).containsExactly("bkg_t_1 tr_A SUCCEEDED - v5");
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "tr_A\n"})
    void anEmptyTransferNumberDoesNotWaitForTheBooking(String empty) {
        pay();
        PayoutOutcome wrong = payout(3, empty, "PENDING", null);

        assertUnfit("returnPayout.payoutRef", wrong);

        assertThat(waiting()).isEmpty();
        give(new PayoutOutcome(wrong.outcomeId(), REF, order, 3, PAID_WITH,
                new ReturnPayout(null, "PENDING", TOTAL, null), AT)); // corrected, under the same id
        give(payout(4, "tr_A", "SUCCEEDED", null));
        give(cancelled(2));
        assertThat(payouts()).containsExactly("bkg_t_1 tr_A SUCCEEDED - v4");
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
    }

    /** Contract 7e and G10: a failed payout says why. The corrected message has the same id. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void aFailedPayoutWithoutAReasonIsRefusedUntilItIsCorrected(String reason) {
        booked();
        give(cancelled(2));
        List<String> told = notices();
        PayoutOutcome wrong = payout(3, null, "FAILED", reason);

        assertUnfit("returnPayout.failureReason", wrong);

        assertThat(payouts()).isEmpty();
        assertThat(notices()).isEqualTo(told);
        give(corrected(wrong));
        assertThat(payouts()).containsExactly("bkg_t_1 - FAILED bank_error v3");
        assertThat(shown()).isEqualTo("CANCELLED FAILED");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void aFailedPayoutWithoutAReasonDoesNotWaitForTheBooking(String reason) {
        pay();
        PayoutOutcome wrong = payout(3, null, "FAILED", reason);

        assertUnfit("returnPayout.failureReason", wrong);

        assertThat(waiting()).isEmpty();
        give(corrected(wrong));
        give(cancelled(2));
        assertThat(payouts()).containsExactly("bkg_t_1 - FAILED bank_error v3");
    }

    /** Java knows years that PostgreSQL can't save. */
    @ParameterizedTest
    @ValueSource(strings = {"+300000-01-01T00:00:00Z", "-10000-01-01T00:00:00Z"})
    void aTimeInAnImpossibleYearIsRefused(String time) {
        booked();

        assertUnfit("occurredAt",
                outcome(REF, order, 2, "CONFIRMED", null, null, PAID_WITH, Instant.parse(time)));

        assertThat(booking()).isEqualTo("bkg_t_1 PENDING_APPROVAL v1");
    }

    /** It has an index in the database, which has a limit. */
    @Test
    void aTransferNumberMayHave512Characters() {
        booked();
        give(cancelled(2));

        assertUnfit("returnPayout.payoutRef", payout(3, "t".repeat(513), "PENDING", null));
        assertThat(payouts()).isEmpty();

        give(payout(4, "t".repeat(512), "PENDING", null));
        assertThat(payouts()).hasSize(1);
    }

    @Test
    void aTransferNumberOf512RareCharactersIsSaved() {
        booked();
        give(cancelled(2));
        String rare = new Random().ints(512, 0x20000, 0x2A6DF).mapToObj(Character::toString).collect(joining());

        assertUnfit("returnPayout.payoutRef", payout(3, "x" + rare, "PENDING", null));
        give(payout(4, rare, "PENDING", null));

        assertThat(payouts()).hasSize(1);
    }

    @Test
    void aNewTransferMayStartAfterAFailedOne() {
        booked();
        give(cancelled(2));
        give(payout(3, "tr_A", "PENDING", null));
        give(payout(4, "tr_A", "FAILED", "bank_error"));
        give(payout(5, "tr_B", "PENDING", null));
        give(payout(6, "tr_B", "SUCCEEDED", null));

        assertThat(payouts()).containsExactly("bkg_t_1 tr_A FAILED bank_error v4", "bkg_t_1 tr_B SUCCEEDED - v6");
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
    }

    @Test
    void aRefusedOrderGetsItsMoneyBackWithoutABookingNumber() {
        pay();
        replies.refused(order, "QUOTE_EXPIRED");
        give(rejected(1, "QUOTE_EXPIRED"));

        give(new PayoutOutcome(id(), null, order, 2, PAID_WITH,
                new ReturnPayout("po_t_1", "SUCCEEDED", TOTAL, null), AT));

        assertThat(shown()).isEqualTo("REJECTED SUCCEEDED");
        assertThat(notices()).contains("IN_APP Your money has been returned / - REJECTED SUCCEEDED");
    }

    /** Review Focus 1: the confirmation was slow and arrives last. */
    @Test
    void oldNewsChangesNothing() {
        booked();
        give(cancelled(3));

        assertThat(give(confirmed(2))).as("we have it, so Team 11 can stop sending").isTrue();
        give(confirmed(3));

        assertThat(booking()).isEqualTo("bkg_t_1 CANCELLED v3");
        assertThat(notices()).containsExactly("IN_APP Your booking was cancelled / bkg_t_1 CANCELLED PENDING");

        give(payout(5, "po_t_1", "SUCCEEDED", null));
        give(payout(4, null, "PENDING", null));
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
    }

    /** Review Focus 3: the two topics have no common order. */
    @Test
    void thePayoutMayArriveBeforeItsCancellation() {
        booked();

        give(payout(4, null, "PENDING", null));
        give(cancelled(3));

        assertThat(shown()).isEqualTo("CANCELLED PENDING");
        assertThat(booking()).isEqualTo("bkg_t_1 CANCELLED v3");
    }

    @Test
    void moneyThatIsBackBeforeTheCancellationArrivesIsNotAnnouncedAsOnItsWay() {
        booked();
        give(payout(5, "po_t_1", "SUCCEEDED", null));
        give(cancelled(3));
        assertThat(notices()).containsExactlyInAnyOrder(
                "IN_APP Your money has been returned / bkg_t_1 CANCELLED SUCCEEDED",
                "IN_APP Your booking was cancelled / bkg_t_1 CANCELLED SUCCEEDED");
        assertThat(texts()).noneMatch(text -> text.contains("on its way back"));
    }

    /** The booking's answer and its news come on different topics too (D2). */
    @ParameterizedTest
    @ValueSource(strings = {"not there yet", "lost", "not usable"})
    void newsBeforeTheAnswerCountsAtOnce(String firstAnswer, CapturedOutput log) {
        pay();
        switch (firstAnswer) {
            case "lost" -> replies.unclear(order, "no answer");
            case "not usable" -> replies.accepted(order, new BookingConfirmation(REF, order, "PENDING_APPROVAL",
                    PAID_WITH, 99, new Inventory(1))); // a new booking starts at version 1
            default -> { }
        }
        assertThat(orderStatus(order)).isEqualTo("not there yet".equals(firstAnswer) ? "SENT" : "UNKNOWN");

        give(confirmed(2));
        assertThat(shown()).isEqualTo("CONFIRMED -");
        assertThat(command()).isEqualTo("ACCEPTED");

        int errors = errorsIn(log);
        replies.accepted(order, new BookingConfirmation(REF, order, "PENDING_APPROVAL", PAID_WITH, 1,
                new Inventory(1)));
        assertThat(booking()).isEqualTo("bkg_t_1 CONFIRMED v2");
        assertThat(errorsIn(log)).as("the same booking, so nothing to report").isEqualTo(errors);
    }

    /** It names a booking we don't know yet, so nothing is shown or told until that booking is known (#152 review). */
    @Test
    void aPayoutBeforeTheAnswerWaitsForItsBooking() {
        pay();

        assertThat(give(payout(3, null, "PENDING", null))).as("we have it, so Team 11 can stop sending").isTrue();
        assertThat(payouts()).isEmpty();
        assertThat(waiting()).containsExactly("RECEIVED v3");

        give(cancelled(2));
        assertThat(shown()).isEqualTo("CANCELLED PENDING");
        assertThat(payouts()).containsExactly("bkg_t_1 - PENDING - v3");
        assertThat(waiting()).containsExactly("PROCESSED v3");
        assertThat(notices()).containsExactly("IN_APP Your booking was cancelled / bkg_t_1 CANCELLED PENDING");
    }

    @Test
    void theAnswerItselfAlsoBringsWaitingPayoutsInTheirOwnOrder() {
        pay();
        give(payout(4, "po_t_1", "SUCCEEDED", null)); // arrives before the failure it follows
        give(payout(3, null, "FAILED", "bank_error"));
        assertThat(notices()).isEmpty();
        assertThat(shown()).isEqualTo("AWAITING_PP -");

        accepted();

        assertThat(payouts()).containsExactly("bkg_t_1 - FAILED bank_error v3", "bkg_t_1 po_t_1 SUCCEEDED - v4");
        assertThat(notices()).containsExactlyInAnyOrder(
                "IN_APP We could not return your money / bkg_t_1 CANCELLED FAILED",
                "IN_APP Your money has been returned / bkg_t_1 CANCELLED SUCCEEDED");
        give(cancelled(2));
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
    }

    /** The inbox also has rows under names of our own. An id of Team 11 that looks like one is still a new id. */
    @ParameterizedTest
    @ValueSource(strings = {"rating:msg_t_1", "set-aside:msg_t_1"})
    void aWaitingPayoutNeverTakesTheRowOfAnotherMessage(String takenId) {
        jdbc.update("INSERT INTO inbox_message (source_system, source_event_id, payload_hash, payload, status, "
                + "processed_at) VALUES ('PP', ?, 'other', '{\"other\":true}', 'PROCESSED', now())", takenId);
        pay();

        give(new PayoutOutcome(takenId, REF, order, 3, PAID_WITH,
                new ReturnPayout("po_t_1", "SUCCEEDED", TOTAL, null), AT));
        assertThat(waiting()).containsExactly("RECEIVED v3");
        give(cancelled(2));

        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
        assertThat(waiting()).containsExactly("PROCESSED v3");
        assertThat(jdbc.queryForObject("SELECT concat(status, ' ', payload) FROM inbox_message "
                + "WHERE source_event_id = ?", String.class, takenId)).isEqualTo("PROCESSED {\"other\": true}");
    }

    @Test
    void aPayoutForAnotherBookingNeverCountsForThisOne(CapturedOutput log) {
        pay();
        PayoutOutcome wrong = new PayoutOutcome(id(), "bkg_not_ours", order, 5, PAID_WITH,
                new ReturnPayout("po_other", "SUCCEEDED", TOTAL, null), AT);
        give(wrong);
        assertThat(notices()).as("we can't know yet whose money it is").isEmpty();

        give(cancelled(3));

        assertThat(shown()).isEqualTo("CANCELLED -");
        assertThat(notices()).containsExactly("IN_APP Your booking was cancelled / bkg_t_1 CANCELLED PENDING");
        assertThat(payouts()).isEmpty();
        assertThat(waiting()).containsExactly("QUARANTINED v5");
        assertThat(log.getOut().lines()).anyMatch(line -> line.contains(" ERROR ") && line.contains(wrong.outcomeId()));

        give(payout(4, "po_t_1", "SUCCEEDED", null)); // the right one, although its version is lower
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
        assertThat(payouts()).containsExactly("bkg_t_1 po_t_1 SUCCEEDED - v4");
    }

    /** Without a booking number the money is for a refused order, so it waits for that refusal (contract 7e). */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aPayoutWithoutANumberWaitsForTheRefusal(boolean answerFirst) {
        pay();
        PayoutOutcome money = new PayoutOutcome(id(), null, order, 2, PAID_WITH,
                new ReturnPayout("po_t_1", "SUCCEEDED", TOTAL, null), AT);
        give(money);
        assertThat(notices()).isEmpty();
        assertThat(payouts()).isEmpty();

        if (answerFirst) {
            replies.refused(order, "QUOTE_EXPIRED");
            assertThat(payouts()).containsExactly("- po_t_1 SUCCEEDED - v2");
        }
        give(rejected(1, "QUOTE_EXPIRED"));

        assertThat(shown()).isEqualTo("REJECTED SUCCEEDED");
        assertThat(payouts()).containsExactly("- po_t_1 SUCCEEDED - v2");
        assertThat(notices()).containsExactlyInAnyOrder("IN_APP Your money has been returned / - REJECTED SUCCEEDED",
                "IN_APP Your booking was not accepted / - REJECTED SUCCEEDED");
    }

    @Test
    void aPayoutWithoutANumberDoesNotCountForABooking() {
        pay();
        give(new PayoutOutcome(id(), null, order, 2, PAID_WITH,
                new ReturnPayout("po_t_1", "SUCCEEDED", TOTAL, null), AT));
        accepted();
        assertThat(payouts()).isEmpty();
        assertThat(notices()).isEmpty();
        assertThat(waiting()).containsExactly("QUARANTINED v2");
    }

    @Test
    void aRefusedOrderHasNoBookingToReturnMoneyFor() {
        pay();
        replies.refused(order, "QUOTE_EXPIRED");
        assertThatExceptionOfType(UnfitOutcomeException.class)
                .isThrownBy(() -> give(payout(2, "po_t_1", "SUCCEEDED", null)))
                .satisfies(e -> assertThat(e.field()).isEqualTo("bookingRef"));
        assertThat(payouts()).isEmpty();
    }

    /** The two kinds of refusal return the money in different ways, so the reason must be the one of the answer (7c). */
    @ParameterizedTest
    @CsvSource({"NOT_FOUND, QUOTE_EXPIRED", "QUOTE_EXPIRED, NOT_FOUND", "QUOTE_EXPIRED, AMOUNT_MISMATCH"})
    void aRefusalWithAnotherReasonThanTheAnswerIsSetAside(String answer, String news) {
        pay();
        replies.refused(order, answer);

        assertUnfit("rejectionReason", rejected(1, news));

        assertThat(command()).isEqualTo("REJECTED " + answer);
        assertThat(notices()).as("no word about the money while the two disagree").isEmpty();

        give(rejected(1, answer));
        assertThat(notices()).hasSize(1);
        assertUnfit("rejectionReason", rejected(2, news));
        assertThat(notices()).hasSize(1);
    }

    @Test
    void anAnswerWithAnotherReasonThanTheRefusalIsReported(CapturedOutput log) {
        pay();
        give(rejected(1, "QUOTE_EXPIRED"));

        replies.refused(order, "QUOTE_EXPIRED");
        assertThat(errorsIn(log)).as("the same answer is no problem").isZero();
        replies.refused(order, "NOT_FOUND");

        assertThat(command()).isEqualTo("REJECTED QUOTE_EXPIRED");
        assertThat(notices()).hasSize(1);
        assertThat(log.getOut().lines()).anyMatch(line -> line.contains(" ERROR ") && line.contains(order.toString()));
    }

    /** PP made no booking, so a number can only belong to something else (contract 7e). */
    @ParameterizedTest
    @CsvSource({"unrelated, false", "unrelated, true", "'', false"})
    void aRefusalThatNamesABookingDoesNotFit(String ref, boolean answerFirst) {
        pay();
        if (answerFirst) {
            replies.refused(order, "QUOTE_EXPIRED");
        }
        String before = shown() + " " + orderStatus(order) + " " + command();

        assertUnfit("bookingRef", outcome(ref, order, 1, "REJECTED", null, "QUOTE_EXPIRED", PAID_WITH, AT));

        assertThat(shown() + " " + orderStatus(order) + " " + command()).isEqualTo(before);
        assertThat(notices()).isEmpty();

        give(rejected(1, "QUOTE_EXPIRED"));
        assertThat(notices()).containsExactly("IN_APP Your booking was not accepted / - REJECTED PENDING");
    }

    /** The provider never had this customer, so all of the money comes back (contract 7c). */
    @ParameterizedTest
    @CsvSource({"1, SUCCEEDED", "12599, PENDING", "12601, FAILED"})
    void aRefusedOrderGetsBackExactlyWhatWasPaid(long cents, String status) {
        pay();
        give(rejected(1, "QUOTE_EXPIRED"));

        assertUnfit("returnPayout.amount", moneyForTheRefusal(2, status, cents));

        assertThat(shown()).isEqualTo("REJECTED -");
        assertThat(payouts()).isEmpty();
        assertThat(notices()).containsExactly("IN_APP Your booking was not accepted / - REJECTED PENDING");

        give(moneyForTheRefusal(2, "SUCCEEDED", 12_600));
        assertThat(shown()).isEqualTo("REJECTED SUCCEEDED");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aWrongAmountThatCameBeforeTheRefusalIsSetAside(boolean answerFirst, CapturedOutput log) {
        pay();
        PayoutOutcome wrong = moneyForTheRefusal(2, "SUCCEEDED", 1);
        assertThat(give(wrong)).as("we can't know yet that the order is refused").isTrue();

        if (answerFirst) {
            replies.refused(order, "QUOTE_EXPIRED");
        }
        give(rejected(1, "QUOTE_EXPIRED"));

        assertThat(shown()).isEqualTo("REJECTED -");
        assertThat(payouts()).isEmpty();
        assertThat(waiting()).containsExactly("QUARANTINED v2");
        assertThat(notices()).containsExactly("IN_APP Your booking was not accepted / - REJECTED PENDING");
        assertThat(log.getOut().lines()).anyMatch(line -> line.contains(" ERROR ") && line.contains(wrong.outcomeId()));
    }

    /** After these two reasons the teams return the money by hand (contract 7c), so PP has no payout to report. */
    @ParameterizedTest
    @CsvSource({"NOT_FOUND, SUCCEEDED", "INVALID_REQUEST, SUCCEEDED", "NOT_FOUND, PENDING", "INVALID_REQUEST, FAILED"})
    void aPayoutForMoneyReturnedByHandIsSetAside(String reason, String status) {
        pay();
        replies.refused(order, reason);
        assertUnfit("returnPayout", moneyForTheRefusal(2, status, 12600));

        give(rejected(1, reason));
        assertUnfit("returnPayout", moneyForTheRefusal(2, status, 12600));

        assertThat(shown()).isEqualTo("REJECTED -");
        assertThat(payouts()).isEmpty();
        assertThat(notices()).containsExactly("IN_APP Your booking was not accepted / - REJECTED -");
    }

    @ParameterizedTest
    @CsvSource({"NOT_FOUND, true", "NOT_FOUND, false", "INVALID_REQUEST, true", "INVALID_REQUEST, false"})
    void aPayoutThatCameBeforeARefusalByHandIsSetAsideToo(String reason, boolean answerFirst, CapturedOutput log) {
        pay();
        PayoutOutcome money = moneyForTheRefusal(2, "SUCCEEDED", 12600);
        assertThat(give(money)).as("we can't know the reason yet").isTrue();

        if (answerFirst) {
            replies.refused(order, reason);
            assertThat(notices()).isEmpty();
        }
        give(rejected(1, reason));

        assertThat(shown()).isEqualTo("REJECTED -");
        assertThat(payouts()).isEmpty();
        assertThat(waiting()).containsExactly("QUARANTINED v2");
        assertThat(notices()).containsExactly("IN_APP Your booking was not accepted / - REJECTED -");
        assertThat(log.getOut().lines()).anyMatch(line -> line.contains(" ERROR ") && line.contains(money.outcomeId()));
    }

    /** What a cancelled booking gives back is the provider's own rule, so another amount than the price is fine there. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aCancelledBookingMayGiveBackAnotherAmount(boolean moneyFirst) {
        booked();
        PayoutOutcome half = new PayoutOutcome(id(), REF, order, 3, PAID_WITH,
                new ReturnPayout("tr_t_1", "SUCCEEDED", new Money(6_300, "USD"), null), AT);
        if (moneyFirst) {
            give(half);
            give(cancelled(2));
        } else {
            give(cancelled(2));
            give(half);
        }
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
        assertThat(jdbc.queryForObject("SELECT amount_minor FROM return_payout WHERE payout_ref = 'tr_t_1'", Long.class))
                .isEqualTo(6_300);
    }

    @Test
    void theSameStatusAgainWithAHigherVersionIsNotToldTwice() {
        booked();
        give(confirmed(2));
        give(confirmed(3));
        assertThat(booking()).isEqualTo("bkg_t_1 CONFIRMED v3");
        assertThat(notices()).hasSize(2); // in-app and email, once

        give(cancelled(4));
        give(cancelled(5));
        assertThat(notices()).hasSize(3);

        give(payout(6, null, "FAILED", "bank_error"));
        give(payout(7, null, "FAILED", "bank_error"));
        assertThat(payouts()).containsExactly("bkg_t_1 - FAILED bank_error v7");
        assertThat(notices()).hasSize(4);
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            no order,               cpOrderId
            version 0,              version
            no time,                occurredAt
            no payment,             originalPaymentRef
            another payment,        originalPaymentRef
            no status,              bookingStatus
            still pending,          bookingStatus
            no number,              bookingRef
            another number,         bookingRef
            cancelled by nobody,    cancelledBy
            cancelled by a robot,   cancelledBy
            refused without reason, rejectionReason
            refused with new code,  rejectionReason
            refused,                bookingStatus
            confirmed and refused,  rejectionReason
            confirmed and cancelled by the provider, cancelledBy
            confirmed and cancelled by the customer, cancelledBy
            confirmed by an empty name,              cancelledBy
            cancelled and refused,  rejectionReason
            refused and cancelled,  cancelledBy
            number with a tab,      bookingRef
            """)
    void bookingNewsThatDoesNotFitIsRefusedWithItsField(String problem, String field) {
        booked();
        BookingOutcome bad = switch (problem) {
            case "no order" -> outcome(REF, null, 2, "CONFIRMED", null, null, PAID_WITH, AT);
            case "version 0" -> confirmed(0);
            case "no time" -> outcome(REF, order, 2, "CONFIRMED", null, null, PAID_WITH, null);
            case "no payment" -> outcome(REF, order, 2, "CONFIRMED", null, null, null, AT);
            case "another payment" -> outcome(REF, order, 2, "CONFIRMED", null, null, "pi_other", AT);
            case "no status" -> outcome(REF, order, 2, null, null, null, PAID_WITH, AT);
            case "still pending" -> outcome(REF, order, 2, "PENDING_APPROVAL", null, null, PAID_WITH, AT);
            case "no number" -> outcome(null, order, 2, "CONFIRMED", null, null, PAID_WITH, AT);
            case "another number" -> outcome("bkg_t_2", order, 2, "CONFIRMED", null, null, PAID_WITH, AT);
            case "cancelled by nobody" -> outcome(REF, order, 2, "CANCELLED", null, null, PAID_WITH, AT);
            case "cancelled by a robot" -> outcome(REF, order, 2, "CANCELLED", "ROBOT", null, PAID_WITH, AT);
            case "refused without reason" -> rejected(2, null);
            case "refused with new code" -> rejected(2, "NO_IDEA");
            case "refused" -> rejected(2, "QUOTE_EXPIRED");
            case "confirmed and refused" -> outcome(REF, order, 2, "CONFIRMED", null, "QUOTE_EXPIRED", PAID_WITH, AT);
            case "confirmed and cancelled by the provider" ->
                outcome(REF, order, 2, "CONFIRMED", "RECEPTIONIST", null, PAID_WITH, AT);
            case "confirmed and cancelled by the customer" ->
                outcome(REF, order, 2, "CONFIRMED", "CUSTOMER", null, PAID_WITH, AT);
            case "confirmed by an empty name" -> outcome(REF, order, 2, "CONFIRMED", "", null, PAID_WITH, AT);
            case "cancelled and refused" ->
                outcome(REF, order, 2, "CANCELLED", "RECEPTIONIST", "QUOTE_EXPIRED", PAID_WITH, AT);
            case "refused and cancelled" ->
                outcome(null, order, 2, "REJECTED", "RECEPTIONIST", "QUOTE_EXPIRED", PAID_WITH, AT);
            case "number with a tab" -> outcome("bkg\tt_1", order, 2, "CONFIRMED", null, null, PAID_WITH, AT);
            default -> throw new AssertionError(problem);
        };

        assertThatExceptionOfType(UnfitOutcomeException.class).isThrownBy(() -> give(bad))
                .satisfies(e -> assertThat(e.field()).isEqualTo(field));

        assertThat(booking()).isEqualTo("bkg_t_1 PENDING_APPROVAL v1");
        assertThat(notices()).isEmpty();
    }

    @Test
    void newsAgainstWhatAlreadyHappenedIsRefused() {
        booked();
        give(cancelled(2));
        assertUnfit("bookingStatus", confirmed(3));
        assertThat(booking()).isEqualTo("bkg_t_1 CANCELLED v2");
    }

    @Test
    void aRefusedOrderIsNotConfirmedLater() {
        pay();
        replies.refused(order, "QUOTE_EXPIRED");
        assertUnfit("bookingStatus", confirmed(2));
        assertUnfit("bookingStatus", cancelled(2));
        assertThat(shown()).isEqualTo("REJECTED -");
    }

    @Test
    void aBookingNumberOfAnotherOrderIsNotTaken() {
        pay();
        assertUnfit("bookingRef", outcome("bkg_seed_b07", order, 2, "CONFIRMED", null, null, PAID_WITH, AT));
        assertUnfit("bookingRef", outcome("b".repeat(65), order, 2, "CONFIRMED", null, null, PAID_WITH, AT));
        assertThat(orderStatus(order)).as("nothing half-saved").isEqualTo("SENT");
    }

    /** The news comes before the answer, so its number is the one we keep. */
    @Test
    void theBookingNumberMayHave64CharactersOfAnyKindButNoControlCharacter() {
        pay();
        assertUnfit("bookingRef", outcome("bkg\u0007t_1", order, 2, "CONFIRMED", null, null, PAID_WITH, AT));
        assertUnfit("bookingRef", outcome("🏨".repeat(65), order, 2, "CONFIRMED", null, null, PAID_WITH, AT));
        String longest = "🏨".repeat(64);

        give(outcome(longest, order, 2, "CONFIRMED", null, null, PAID_WITH, AT));

        assertThat(booking()).isEqualTo(longest + " CONFIRMED v2");
    }

    /** News that says two things at once is no decision, also for an order whose answer hasn't come yet. */
    @Test
    void newsThatContradictsItselfChangesNothingAndTheCorrectOneStillCounts() {
        pay();
        assertUnfit("rejectionReason", outcome(REF, order, 2, "CONFIRMED", null, "QUOTE_EXPIRED", PAID_WITH, AT));
        assertUnfit("cancelledBy", outcome(null, order, 1, "REJECTED", "CUSTOMER", "QUOTE_EXPIRED", PAID_WITH, AT));
        assertThat(orderStatus(order)).isEqualTo("SENT");
        assertThat(notices()).isEmpty();

        give(confirmed(2));

        assertThat(shown()).isEqualTo("CONFIRMED -");
    }

    @Test
    void anOrderNobodyPaidGetsNoNews() {
        assertUnfit("originalPaymentRef", confirmed(2));
        assertThatExceptionOfType(UnfitOutcomeException.class)
                .isThrownBy(() -> give(payout(2, null, "PENDING", null)));
        assertThat(orderStatus(order)).isEqualTo("DRAFT");
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            no order,             cpOrderId
            version 0,            version
            another payment,      originalPaymentRef
            another number,       bookingRef
            no number,            bookingRef
            no payout,            returnPayout
            no status,            returnPayout.status
            unknown status,       returnPayout.status
            no amount,            returnPayout.amount
            nothing,              returnPayout.amount
            another currency,     returnPayout.amount
            returned without ref, returnPayout.payoutRef
            ref of another one,   returnPayout.payoutRef
            reason while pending, returnPayout.failureReason
            reason when returned, returnPayout.failureReason
            """)
    void payoutNewsThatDoesNotFitIsRefusedWithItsField(String problem, String field) {
        booked();
        ReturnPayout fine = new ReturnPayout(null, "PENDING", TOTAL, null);
        PayoutOutcome bad = switch (problem) {
            case "no order" -> new PayoutOutcome(id(), REF, null, 3, PAID_WITH, fine, AT);
            case "version 0" -> payout(0, null, "PENDING", null);
            case "another payment" -> new PayoutOutcome(id(), REF, order, 3, "pi_other", fine, AT);
            case "another number" -> new PayoutOutcome(id(), "bkg_t_2", order, 3, PAID_WITH, fine, AT);
            case "no number" -> new PayoutOutcome(id(), null, order, 3, PAID_WITH, fine, AT);
            case "no payout" -> new PayoutOutcome(id(), REF, order, 3, PAID_WITH, null, AT);
            case "no status" -> payout(3, null, null, null);
            case "unknown status" -> payout(3, null, "ON_HOLD", null);
            case "no amount" -> new PayoutOutcome(id(), REF, order, 3, PAID_WITH,
                    new ReturnPayout(null, "PENDING", null, null), AT);
            case "nothing" -> new PayoutOutcome(id(), REF, order, 3, PAID_WITH,
                    new ReturnPayout(null, "PENDING", new Money(0, "USD"), null), AT);
            case "another currency" -> new PayoutOutcome(id(), REF, order, 3, PAID_WITH,
                    new ReturnPayout(null, "PENDING", new Money(12_600, "VND"), null), AT);
            case "returned without ref" -> payout(3, " ", "SUCCEEDED", null);
            case "ref of another one" -> payout(3, "po_seed_b11", "SUCCEEDED", null);
            case "reason while pending" -> payout(3, null, "PENDING", "recipient_account_invalid");
            case "reason when returned" -> payout(3, "tr_t_1", "SUCCEEDED", "recipient_account_invalid");
            default -> throw new AssertionError(problem);
        };

        assertThatExceptionOfType(UnfitOutcomeException.class).isThrownBy(() -> give(bad))
                .satisfies(e -> assertThat(e.field()).isEqualTo(field));

        assertThat(payouts()).isEmpty();
        assertThat(notices()).isEmpty();
    }

    @Test
    void moneyThatCameBackIsNotReturnedAgain() {
        booked();
        give(payout(3, "po_t_1", "SUCCEEDED", null));
        for (PayoutOutcome odd : List.of(payout(4, "po_t_2", "SUCCEEDED", null), payout(4, "po_t_1", "FAILED", "bank"),
                payout(4, null, "PENDING", null))) {
            assertThatExceptionOfType(UnfitOutcomeException.class).isThrownBy(() -> give(odd))
                    .satisfies(e -> assertThat(e.field()).isEqualTo("returnPayout.status"));
        }
        assertThat(payouts()).containsExactly("bkg_t_1 po_t_1 SUCCEEDED - v3");
    }

    @Test
    void theAmountThatCameBackNeverChanges() {
        booked();
        give(cancelled(2));
        give(payout(3, "tr_t_1", "SUCCEEDED", null));
        List<String> told = texts();

        assertUnfit("returnPayout.amount", new PayoutOutcome(id(), REF, order, 4, PAID_WITH,
                new ReturnPayout("tr_t_1", "SUCCEEDED", new Money(1, "USD"), null), AT));

        assertThat(jdbc.queryForObject("SELECT amount_minor FROM return_payout WHERE payout_ref = 'tr_t_1'", Long.class))
                .isEqualTo(12_600);
        give(payout(5, "tr_t_1", "SUCCEEDED", null));
        assertThat(payouts()).containsExactly("bkg_t_1 tr_t_1 SUCCEEDED - v5");
        assertThat(texts()).isEqualTo(told);
    }

    /** A wrong number never waits: then PP's corrected message with the same id would come too late. */
    @ParameterizedTest
    @ValueSource(strings = {"bkg_t_1\n", "", "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"})
    void aPayoutWithAnImpossibleNumberDoesNotWaitForItsBooking(String ref) {
        pay();
        ReturnPayout money = new ReturnPayout("tr_t_1", "SUCCEEDED", TOTAL, null);
        String outcomeId = id();

        assertUnfit("bookingRef", new PayoutOutcome(outcomeId, ref, order, 3, PAID_WITH, money, AT));

        assertThat(waiting()).isEmpty();
        give(new PayoutOutcome(outcomeId, REF, order, 3, PAID_WITH, money, AT));
        give(cancelled(2));
        assertThat(shown()).isEqualTo("CANCELLED SUCCEEDED");
    }

    @Test
    void newsAboutAnOrderWeDoNotHave() {
        UUID unknown = UUID.randomUUID();
        assertThat(give(outcome(REF, unknown, 2, "CONFIRMED", null, null, PAID_WITH, AT))).isFalse();
        assertThat(give(new PayoutOutcome(id(), REF, unknown, 2, PAID_WITH,
                new ReturnPayout(null, "PENDING", TOTAL, null), AT))).isFalse();
    }

    /** Whoever saves the message decides: both are saved, or neither. */
    @Test
    void theNewsBelongsToTheCallersTransaction() {
        booked();
        new TransactionTemplate(transactions).executeWithoutResult(open -> {
            outcomes.booking(confirmed(2));
            open.setRollbackOnly();
        });
        assertThat(booking()).isEqualTo("bkg_t_1 PENDING_APPROVAL v1");
        assertThat(notices()).isEmpty();

        assertThatThrownBy(() -> outcomes.booking(confirmed(2))).isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> outcomes.payout(payout(2, null, "PENDING", null)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private void pay() {
        UUID key = UUID.randomUUID();
        payments.payOrder(LIV, order.toString(), key);
        results.paid(jdbc.queryForObject("SELECT payment_id FROM payment_attempt WHERE idempotency_key = ?",
                UUID.class, key), PAID_WITH, TOTAL, Instant.parse("2027-03-05T03:59:12Z"));
    }

    private void booked() {
        pay();
        accepted();
    }

    private void accepted() {
        replies.accepted(order, new BookingConfirmation(REF, order, "PENDING_APPROVAL", PAID_WITH, 1,
                new Inventory(1)));
    }

    private boolean give(BookingOutcome news) {
        return new TransactionTemplate(transactions).execute(open -> outcomes.booking(news));
    }

    private boolean give(PayoutOutcome news) {
        return new TransactionTemplate(transactions).execute(open -> outcomes.payout(news));
    }

    private void assertUnfit(String field, BookingOutcome news) {
        assertThatExceptionOfType(UnfitOutcomeException.class).isThrownBy(() -> give(news))
                .satisfies(e -> assertThat(e.field()).isEqualTo(field));
    }

    private void assertUnfit(String field, PayoutOutcome news) {
        assertThatExceptionOfType(UnfitOutcomeException.class).isThrownBy(() -> give(news))
                .satisfies(e -> assertThat(e.field()).isEqualTo(field));
    }

    private BookingOutcome confirmed(long version) {
        return outcome(REF, order, version, "CONFIRMED", null, null, PAID_WITH, AT);
    }

    private BookingOutcome cancelled(long version) {
        return outcome(REF, order, version, "CANCELLED", "RECEPTIONIST", null, PAID_WITH, AT);
    }

    private BookingOutcome rejected(long version, String reason) {
        return outcome(null, order, version, "REJECTED", null, reason, PAID_WITH, AT);
    }

    private static BookingOutcome outcome(String ref, UUID order, long version, String status, String cancelledBy,
            String reason, String paymentRef, Instant at) {
        return new BookingOutcome(id(), ref, order, version, status, cancelledBy, reason, paymentRef, at);
    }

    private PayoutOutcome payout(long version, String payoutRef, String status, String failure) {
        return new PayoutOutcome(id(), REF, order, version, PAID_WITH,
                new ReturnPayout(payoutRef, status, TOTAL, failure), AT);
    }

    private PayoutOutcome corrected(PayoutOutcome wrong) {
        return new PayoutOutcome(wrong.outcomeId(), REF, order, wrong.version(), PAID_WITH,
                new ReturnPayout(null, "FAILED", TOTAL, "bank_error"), AT);
    }

    /** For a refused order, so without a booking number. */
    private PayoutOutcome moneyForTheRefusal(long version, String status, long cents) {
        return new PayoutOutcome(id(), null, order, version, PAID_WITH,
                new ReturnPayout("SUCCEEDED".equals(status) ? "tr_t_1" : null, status, new Money(cents, "USD"),
                        "FAILED".equals(status) ? "bank_error" : null), AT);
    }

    private static String id() {
        return "out_" + UUID.randomUUID();
    }

    /** The booking's status and the money's, as My Bookings shows them. */
    private String shown() {
        var page = pages.order(LIV, order.toString());
        return page.status() + " " + (page.returnPayoutStatus() == null ? "-" : page.returnPayoutStatus());
    }

    private String booking() {
        return jdbc.queryForObject("SELECT concat(booking_ref, ' ', booking_status, ' v', partner_version) "
                + "FROM booking_mirror WHERE order_id = ?", String.class, order);
    }

    private String command() {
        return jdbc.queryForObject("SELECT concat_ws(' ', status, failure_code) FROM booking_command "
                + "WHERE order_id = ? AND kind = 'CREATE'", String.class, order);
    }

    private List<String> payouts() {
        return jdbc.queryForList("""
                SELECT concat(COALESCE(r.booking_ref, '-'), ' ', COALESCE(payout_ref, '-'), ' ', r.status, ' ',
                              COALESCE(r.failure_reason, '-'), ' v', r.partner_version)
                  FROM return_payout r JOIN payment_attempt USING (payment_id) WHERE order_id = ?
                 ORDER BY r.partner_version""", String.class, order);
    }

    /** Payout news that came before its booking, and what became of it. */
    private List<String> waiting() {
        return jdbc.queryForList("SELECT concat(status, ' v', payload ->> 'version') FROM inbox_message "
                + "WHERE payload ->> 'cpOrderId' = ? ORDER BY received_at", String.class, order.toString());
    }

    private List<String> notices() {
        return jdbc.queryForList("""
                SELECT concat(channel, ' ', content_snapshot ->> 'title', ' / ',
                              COALESCE(content_snapshot -> 'booking' ->> 'bookingRef', '-'), ' ',
                              content_snapshot -> 'booking' ->> 'bookingStatus', ' ',
                              COALESCE(content_snapshot -> 'booking' ->> 'returnPayoutStatus', '-'))
                  FROM notification WHERE order_id = ?""", String.class, order);
    }

    private List<String> texts() {
        return jdbc.queryForList("SELECT content_snapshot ->> 'body' FROM notification WHERE order_id = ?",
                String.class, order);
    }

    /** Only the errors about this order: other test classes still run Kafka listeners that log their own. */
    private int errorsIn(CapturedOutput log) {
        return (int) log.getOut().lines().filter(line -> line.contains(" ERROR ") && line.contains(order.toString()))
                .count();
    }
}
