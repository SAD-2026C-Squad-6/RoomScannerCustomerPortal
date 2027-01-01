package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository;
import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository.LockedOrder;
import com.roomscanner.cp.bookingpayment.repository.ReturnPayoutRepository;
import com.roomscanner.cp.bookingpayment.repository.ReturnPayoutRepository.Payout;
import com.roomscanner.cp.eventnotification.api.BookingNotice;
import com.roomscanner.cp.eventnotification.api.BookingNoticeType;
import com.roomscanner.cp.eventnotification.api.BookingStatus;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.eventnotification.api.PayoutStatus;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelConfirmation;
import com.roomscanner.cp.shared.partner.UnfitOutcomeException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Applies PP's news about a paid order (contract 7e) and tells the customer. Rules: docs/plans/backend/120-booking-outcomes-plan.md
 * §3. The booking and the money each keep PP's last version, because the two kinds of news arrive in no fixed order.
 */
@Service
class OutcomeService implements BookingOutcomes {

    private static final Logger log = LoggerFactory.getLogger(OutcomeService.class);
    private static final Set<String> CANCELLERS = Set.of("CUSTOMER", "RECEPTIONIST");

    private final BookingCommandRepository orders;
    private final ReturnPayoutRepository payouts;
    // Lazy: Notifications needs Premium, and Premium needs this module's payments (#33 §5.1).
    private final ObjectProvider<NotificationApi> notifications;
    private final ObjectMapper json;

    OutcomeService(BookingCommandRepository orders, ReturnPayoutRepository payouts,
            ObjectProvider<NotificationApi> notifications, ObjectMapper json) {
        this.orders = orders;
        this.payouts = payouts;
        this.notifications = notifications;
        this.json = json;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean booking(BookingOutcome news) {
        checkAlways(news.cpOrderId(), news.version(), news.occurredAt());
        Optional<LockedOrder> found = orders.lockOrder(news.cpOrderId());
        if (found.isEmpty()) {
            return false;
        }
        LockedOrder order = found.get();
        UUID payment = paymentOf(order, news.originalPaymentRef());
        switch (Objects.toString(news.bookingStatus())) {
            case "CONFIRMED" -> {
                checkEmpty(news.cancelledBy(), "cancelledBy", news);
                checkEmpty(news.rejectionReason(), "rejectionReason", news);
                confirmed(withBooking(order, news), news);
            }
            case "CANCELLED" -> {
                checkCanceller(news.cancelledBy());
                checkEmpty(news.rejectionReason(), "rejectionReason", news);
                cancelled(withBooking(order, news), payment, news.version(), news.cancelledBy(), news.occurredAt());
            }
            case "REJECTED" -> {
                checkEmpty(news.cancelledBy(), "cancelledBy", news);
                rejected(order, payment, news);
            }
            default -> throw new UnfitOutcomeException("bookingStatus", "must be CONFIRMED, CANCELLED or REJECTED");
        }
        return true;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean payout(PayoutOutcome news) {
        checkAlways(news.cpOrderId(), news.version(), news.occurredAt());
        Optional<LockedOrder> found = orders.lockOrder(news.cpOrderId());
        if (found.isEmpty()) {
            return false;
        }
        LockedOrder order = found.get();
        UUID payment = paymentOf(order, news.originalPaymentRef());
        ReturnPayout payout = news.returnPayout();
        checkPayout(order, payout);
        // Before it can wait: a message that waits is saved under its outcomeId, so a corrected one would come too late.
        check(news.bookingRef() == null || BookingAnswers.isBookingNumber(news.bookingRef()), "bookingRef",
                "is empty, too long or has a control character");
        if (order.bookingRef() == null && !"REJECTED".equals(order.status())) {
            // Its booking number can't be checked yet, so it changes nothing and nobody is told.
            payouts.keepWaiting(news.outcomeId(), json.writeValueAsString(news));
            log.info("The return payout {} of order {} waits until we know the booking or its refusal",
                    news.outcomeId(), order.orderId());
            return true;
        }
        // Both are null for a refused order: PP returns the money, but there is no booking.
        check(Objects.equals(order.bookingRef(), news.bookingRef()), "bookingRef",
                "is not the booking number of this order");
        // For some refusals both teams return the money by hand (7c). Then only a person knows if it is really back.
        orders.findRefusal(order.orderId()).filter(BookingAnswers.MONEY_BY_HAND::contains).ifPresent(reason ->
                check(false, "returnPayout", "doesn't fit: after " + reason + " the money is returned by hand"));
        // A refused order gives back all of it (7c). What a cancelled booking gives back is the provider's own rule.
        check(order.bookingRef() != null || payout.amount().equals(order.total()), "returnPayout.amount",
                "must be the amount paid: the order was refused");

        Optional<Payout> latest = payouts.findLatest(payment);
        if (latest.isPresent() && news.version() <= latest.get().version()) {
            logOld(order, news.version());
            return true;
        }
        if (savePayout(order, payment, latest, payout, news.version())) {
            tellPayout(order, news.version(), news.bookingRef(), payout);
        }
        return true;
    }

    /**
     * Call it as soon as the order is booked or refused, in the same transaction: now the payouts that came too early
     * can be checked. One that doesn't fit is set aside for a person, like any other message that doesn't fit.
     */
    public void applyWaitingPayouts(UUID orderId) {
        for (String waiting : payouts.findWaiting(orderId)) {
            PayoutOutcome news = json.readValue(waiting, PayoutOutcome.class);
            String problem = null;
            try {
                payout(news);
            } catch (UnfitOutcomeException e) {
                problem = e.getMessage();
                log.error("PP's return payout {} doesn't fit order {} and is set aside, please check it with PP: {}",
                        news.outcomeId(), orderId, problem);
            }
            payouts.endWaiting(news.outcomeId(), problem);
        }
    }

    /**
     * PP's answer to the customer's cancel request (contract 7d): the same as {@code CANCELLED} news, with the first
     * news about the money in it. Runs in the caller's transaction. Everything is checked before anything is changed,
     * so after an {@link UnfitOutcomeException} the caller can still save that the answer was no use.
     */
    public void cancelAnswer(UUID cpOrderId, CancelConfirmation answer) {
        check(answer.version() >= 1, "version", "must be 1 or higher");
        checkTime(answer.cancelledAt(), "cancelledAt");
        check("CANCELLED".equals(answer.bookingStatus()), "bookingStatus", "must be CANCELLED");
        checkCanceller(answer.cancelledBy());
        Optional<LockedOrder> found = orders.lockOrder(cpOrderId);
        if (found.isEmpty()) {
            return;
        }
        LockedOrder order = found.get();
        boolean known = "CANCELLED".equals(order.bookingStatus());
        check(order.bookingRef() != null && order.bookingRef().equals(answer.bookingRef()), "bookingRef",
                "is not the booking number of this order");
        check(known || answer.version() > order.version(), "version", "is older than the booking we have");
        UUID payment = paymentOf(order, answer.originalPaymentRef());

        ReturnPayout payout = answer.returnPayout();
        checkPayout(order, payout);
        Optional<Payout> latest = payouts.findLatest(payment);
        boolean newer = latest.isEmpty() || answer.version() > latest.get().version();
        // The notice about the cancellation also says what happens to the money, so only add one if it was told before.
        if (newer && savePayout(order, payment, latest, payout, answer.version()) && known) {
            tellPayout(order, answer.version(), order.bookingRef(), payout);
        }
        cancelled(order, payment, answer.version(), answer.cancelledBy(), answer.cancelledAt());
    }

    private void confirmed(LockedOrder order, BookingOutcome news) {
        if (news.version() <= order.version()) {
            logOld(order, news.version());
            return;
        }
        check(!"CANCELLED".equals(order.bookingStatus()), "bookingStatus", "can't be CONFIRMED: it is cancelled");
        orders.confirmBooking(order.orderId(), news.version(), news.occurredAt());
        if (!"CONFIRMED".equals(order.bookingStatus())) {
            log.info("Order {} is confirmed (version {})", order.orderId(), news.version());
            tell(order, BookingNoticeType.CONFIRMED, news.version(), BookingStatus.CONFIRMED, order.bookingRef(), null,
                    order.total());
        }
    }

    private void cancelled(LockedOrder order, UUID payment, long version, String by, Instant at) {
        if (version <= order.version()) {
            logOld(order, version);
            return;
        }
        orders.cancelBooking(order.orderId(), version, by, at);
        // The customer wanted this too, so an open request is done, not refused.
        orders.setCancelStatus(order.orderId(), "ACCEPTED", null);
        if (!"CANCELLED".equals(order.bookingStatus())) {
            log.info("Order {} is cancelled by the {} (version {})", order.orderId(), by, version);
            tell(order, BookingNoticeType.CANCELLED, version, BookingStatus.CANCELLED, order.bookingRef(),
                    moneyBack(payment), order.total());
        }
    }

    private void rejected(LockedOrder order, UUID payment, BookingOutcome news) {
        String reason = news.rejectionReason();
        boolean byHand = reason != null && BookingAnswers.MONEY_BY_HAND.contains(reason);
        check(byHand || reason != null && BookingAnswers.REFUSALS.contains(reason), "rejectionReason",
                "is missing or unknown");
        check(!"ACCEPTED".equals(order.status()), "bookingStatus", "can't be REJECTED: the order is booked");
        check(news.bookingRef() == null, "bookingRef", "must be null: a refused order has no booking");
        // The reason decides who returns the money (7c), so with two reasons a person must ask PP first.
        orders.findRefusal(order.orderId()).ifPresent(saved ->
                check(saved.equals(reason), "rejectionReason", "is not the reason we have: " + saved));
        if (!orders.recordRejection(order.orderId(), reason, json.writeValueAsString(news))) {
            logOld(order, news.version());
            return;
        }
        log.info("Order {} is refused by PP: {}", order.orderId(), reason);
        applyWaitingPayouts(order.orderId());
        if (byHand && !"REJECTED".equals(order.status())) {
            BookingAnswers.reportMoneyByHand(order.orderId(), reason);
        }
        tell(order, BookingNoticeType.REJECTED, news.version(), BookingStatus.REJECTED, null,
                byHand ? null : moneyBack(payment), order.total());
    }

    /** The order with its booking. If the news is faster than PP's answer, the news itself says that PP has booked it. */
    private LockedOrder withBooking(LockedOrder order, BookingOutcome news) {
        String ref = news.bookingRef();
        check(!"REJECTED".equals(order.status()), "bookingStatus", "can't be " + news.bookingStatus()
                + ": the order was refused");
        check(BookingAnswers.isBookingNumber(ref), "bookingRef", "is missing, too long or has a control character");
        if (order.bookingRef() != null) {
            check(order.bookingRef().equals(ref), "bookingRef", "is not the booking number of this order");
            return order;
        }
        check(orders.insertBooking(order.orderId(), new BookingConfirmation(ref, order.orderId(), "PENDING_APPROVAL",
                news.originalPaymentRef(), 0, null)), "bookingRef", "belongs to another order");
        orders.setStatus(order.orderId(), "ACCEPTED", null, json.writeValueAsString(news));
        log.info("Order {} is booked at PP: its news came before the answer", order.orderId());
        applyWaitingPayouts(order.orderId());
        return orders.lockOrder(order.orderId()).orElseThrow();
    }

    /** @return whether the customer has something new to know */
    private boolean savePayout(LockedOrder order, UUID payment, Optional<Payout> latest, ReturnPayout payout,
            long version) {
        Payout before = latest.orElse(null);
        // The same payout goes on, or a new one starts after a failed one.
        boolean same = before != null && ("PENDING".equals(before.status())
                || Objects.equals(before.payoutRef(), payout.payoutRef()) && (payout.payoutRef() != null
                        || before.status().equals(payout.status())));
        check(before == null || !"SUCCEEDED".equals(before.status()) || same && "SUCCEEDED".equals(payout.status()),
                "returnPayout.status", "can't change: the money is already returned");
        check(before == null || !"SUCCEEDED".equals(before.status()) || before.amount() == payout.amount().amount(),
                "returnPayout.amount", "can't change: the money is already returned");
        // A transfer is known by its number (7d). While one is on its way, another number can't be about it.
        check(before == null || !"PENDING".equals(before.status()) || before.payoutRef() == null
                        || payout.payoutRef() == null || before.payoutRef().equals(payout.payoutRef()),
                "returnPayout.payoutRef", "can't change: the first transfer is still on its way");
        check(payout.payoutRef() == null || !payouts.isRefTaken(payout.payoutRef(), same ? before.returnPayoutId() : null),
                "returnPayout.payoutRef", "belongs to another payout");
        if (same) {
            payouts.update(before.returnPayoutId(), payout, version);
        } else {
            payouts.insert(payment, order.bookingRef(), payout, version);
        }
        log.info("The return payout of order {} is {} (version {})", order.orderId(), payout.status(), version);
        return !same || !before.status().equals(payout.status());
    }

    /** A field that has nothing to say is null (7e). With a value, the news says two things at once and we can't choose. */
    private static void checkEmpty(String value, String field, BookingOutcome news) {
        check(value == null, field, "must be null when the booking is " + news.bookingStatus());
    }

    private static void checkAlways(UUID cpOrderId, long version, Instant occurredAt) {
        check(cpOrderId != null, "cpOrderId", "is missing");
        check(version >= 1, "version", "must be 1 or higher");
        checkTime(occurredAt, "occurredAt");
    }

    /** Java also knows years that PostgreSQL can't save. */
    private static void checkTime(Instant time, String field) {
        check(time != null, field, "is missing");
        int year = time.atOffset(ZoneOffset.UTC).getYear();
        check(year >= 1970 && year <= 9999, field, "is not in a year from 1970 to 9999");
    }

    private static void checkCanceller(String cancelledBy) {
        check(cancelledBy != null && CANCELLERS.contains(cancelledBy), "cancelledBy",
                "must be CUSTOMER or RECEPTIONIST");
    }

    private UUID paymentOf(LockedOrder order, String paymentRef) {
        check(paymentRef != null, "originalPaymentRef", "is missing");
        return payouts.findPayment(order.orderId(), paymentRef).orElseThrow(
                () -> new UnfitOutcomeException("originalPaymentRef", "is not the payment of this order"));
    }

    private static void checkPayout(LockedOrder order, ReturnPayout payout) {
        check(payout != null, "returnPayout", "is missing");
        String status = payout.status();
        check("PENDING".equals(status) || "SUCCEEDED".equals(status) || "FAILED".equals(status), "returnPayout.status",
                "must be PENDING, SUCCEEDED or FAILED");
        Money amount = payout.amount();
        check(amount != null && amount.amount() > 0 && order.total().currency().equals(amount.currency()),
                "returnPayout.amount", "must be more than 0, in the currency of the payment");
        String ref = payout.payoutRef();
        check(ref != null || !"SUCCEEDED".equals(status), "returnPayout.payoutRef", "is missing");
        // No transfer yet is null (7d). Saved as a number, an empty text would make the real one look like a second transfer.
        check(ref == null || !ref.isBlank() && !BookingOutcomes.isTooLong(ref)
                && ref.codePoints().noneMatch(Character::isISOControl),
                "returnPayout.payoutRef", "is empty, too long or has a control character");
        String reason = payout.failureReason();
        check("FAILED".equals(status) || reason == null, "returnPayout.failureReason",
                "must be null when the payout is " + status);
        // A failed payout says why (G10). Once saved without it, a corrected message with the same version is ignored.
        check(!"FAILED".equals(status) || reason != null && !reason.isBlank(), "returnPayout.failureReason",
                "is missing or empty: a failed payout needs the gateway's cause");
    }

    private static void check(boolean fits, String field, String issue) {
        if (!fits) {
            throw new UnfitOutcomeException(field, issue);
        }
    }

    /** PP returns the money for every cancelled or refused booking, so it is on its way before PP says so (D7). */
    private PayoutStatus moneyBack(UUID payment) {
        return payouts.findLatest(payment).map(payout -> PayoutStatus.valueOf(payout.status()))
                .orElse(PayoutStatus.PENDING);
    }

    /** Nothing for {@code PENDING}: the notice about the cancellation or the refusal says that the money is on its way. */
    private void tellPayout(LockedOrder order, long version, String bookingRef, ReturnPayout payout) {
        if ("PENDING".equals(payout.status())) {
            return;
        }
        // Money only comes back for a cancelled or a refused booking, also when that news is still on its way.
        tell(order, "SUCCEEDED".equals(payout.status()) ? BookingNoticeType.PAYOUT_SUCCEEDED
                        : BookingNoticeType.PAYOUT_FAILED, version,
                bookingRef == null ? BookingStatus.REJECTED : BookingStatus.CANCELLED, bookingRef,
                PayoutStatus.valueOf(payout.status()), payout.amount());
    }

    private void tell(LockedOrder order, BookingNoticeType type, long version, BookingStatus status, String bookingRef,
            PayoutStatus moneyBack, Money amount) {
        notifications.getObject().notifyBookingOutcome(new BookingNotice(order.customerId(), order.orderId(), version,
                type, bookingRef, status, moneyBack, order.hotelName(), order.roomName(), order.checkIn(),
                order.checkOut(), order.quantity(), amount));
    }

    private static void logOld(LockedOrder order, long version) {
        log.info("Old news about order {} (version {}) changes nothing", order.orderId(), version);
    }
}
