package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository;
import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository.LockedOrder;
import com.roomscanner.cp.eventnotification.api.BookingStatus;
import com.roomscanner.cp.eventnotification.api.CancellationRefusedNotice;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.shared.partner.BookingReplies;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import com.roomscanner.cp.shared.partner.PartnerClient.CancelConfirmation;
import com.roomscanner.cp.shared.partner.UnfitOutcomeException;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Applies PP's answers: to a paid order (contract 7c) and to a cancel request (7d). For an order, the first real
 * answer, accepted or refused, stays. Until then the order is open, also after we stopped asking: the customer has paid,
 * so PP's answer counts whenever it comes. The notice to the customer and the money back come with PP's news
 * ({@link OutcomeService}).
 */
@Service
class BookingAnswers implements BookingReplies {

    private static final Logger log = LoggerFactory.getLogger(BookingAnswers.class);
    private static final Set<String> OPEN = Set.of("SENT", "UNKNOWN");

    /** PP gives the money back by itself. */
    static final Set<String> REFUSALS =
            Set.of("INSUFFICIENT_AVAILABILITY", "AMOUNT_MISMATCH", "QUOTE_EXPIRED");
    /** Should never happen after a payment. The two teams return the money by hand (agreed 3 Dec). */
    static final Set<String> MONEY_BY_HAND = Set.of("NOT_FOUND", "INVALID_REQUEST");

    /** The only refusal of a cancellation that should happen: the first day of the stay has started. */
    private static final String CANCEL_CLOSED = "CANCELLATION_CLOSED";
    private static final Set<String> CANCEL_MISTAKES = Set.of("NOT_FOUND", "INVALID_REQUEST");

    private final BookingCommandRepository commands;
    private final OutcomeService outcomes;
    // Lazy, for the same reason as in OutcomeService.
    private final ObjectProvider<NotificationApi> notifications;
    private final ObjectMapper json;

    BookingAnswers(BookingCommandRepository commands, OutcomeService outcomes,
            ObjectProvider<NotificationApi> notifications, ObjectMapper json) {
        this.commands = commands;
        this.outcomes = outcomes;
        this.notifications = notifications;
        this.json = json;
    }

    @Override
    @Transactional
    public void accepted(UUID cpOrderId, BookingConfirmation booking) {
        String status = lockStatus(cpOrderId);
        if (!OPEN.contains(status)) {
            if ("REJECTED".equals(status)) {
                reportSecondAnswer(cpOrderId, "refused at first, now booked");
            } else if ("ACCEPTED".equals(status) && !commands.isBookedAs(cpOrderId, booking.bookingRef())) {
                reportSecondAnswer(cpOrderId, "booked under two numbers");
            }
            return;
        }
        String reply = json.writeValueAsString(booking);
        String problem = problemWith(cpOrderId, booking);
        if (problem == null && !commands.insertBooking(cpOrderId, booking)) {
            problem = "its booking number belongs to another order";
        }
        if (problem != null) {
            askAPerson(cpOrderId, "PP's answer can't be used, " + problem, reply);
            return;
        }
        commands.setStatus(cpOrderId, "ACCEPTED", null, reply);
        outcomes.applyWaitingPayouts(cpOrderId);
        log.info("Order {} is booked at PP and waits for the receptionist", cpOrderId);
    }

    @Override
    @Transactional
    public void refused(UUID cpOrderId, String code) {
        String status = lockStatus(cpOrderId);
        if (!OPEN.contains(status)) {
            if ("ACCEPTED".equals(status)) {
                reportSecondAnswer(cpOrderId, "booked at first, now refused with " + code);
            }
            commands.findRefusal(cpOrderId).filter(saved -> !saved.equals(code)).ifPresent(saved ->
                    reportSecondAnswer(cpOrderId, "refused with " + saved + " at first, now with " + code));
            return;
        }
        if (MONEY_BY_HAND.contains(code)) {
            reportMoneyByHand(cpOrderId, code);
        } else if (REFUSALS.contains(code)) {
            log.info("PP refused order {}: {}", cpOrderId, code);
        } else {
            askAPerson(cpOrderId, "PP answered with an unknown error code, " + code, null);
            return;
        }
        commands.setStatus(cpOrderId, "REJECTED", code, null);
        outcomes.applyWaitingPayouts(cpOrderId);
    }

    @Override
    @Transactional
    public void unclear(UUID cpOrderId, String reason) {
        if (OPEN.contains(lockStatus(cpOrderId))) {
            askAPerson(cpOrderId, reason, null);
        }
    }

    @Override
    @Transactional
    public boolean cancelled(UUID cpOrderId, CancelConfirmation answer) {
        try {
            outcomes.cancelAnswer(cpOrderId, answer);
            return true;
        } catch (UnfitOutcomeException e) {
            cancelUnclear(cpOrderId, "PP's answer can't be used, " + e.getMessage());
            return false;
        }
    }

    @Override
    @Transactional
    public boolean cancelRefused(UUID cpOrderId, String code) {
        if (!CANCEL_CLOSED.equals(code) && !CANCEL_MISTAKES.contains(code)) {
            cancelUnclear(cpOrderId, "PP answered with an unknown error code, " + code);
            return false;
        }
        LockedOrder order = commands.lockOrder(cpOrderId).orElse(null);
        if (order == null) {
            return true;
        }
        // Empty when the provider cancelled the booking in the meantime: then nothing was refused.
        commands.setCancelStatus(cpOrderId, "REJECTED", code).ifPresent(command -> {
            if (CANCEL_MISTAKES.contains(code)) {
                log.error("PP refused to cancel order {} with {}, so the two teams disagree about it. Please ask PP.",
                        cpOrderId, code);
            } else {
                log.info("PP refused to cancel order {}: its first day has started", cpOrderId);
            }
            notifications.getObject().notifyCancellationRefused(new CancellationRefusedNotice(order.customerId(),
                    cpOrderId, command, order.bookingRef(), BookingStatus.valueOf(order.bookingStatus()),
                    order.hotelName()));
        });
        return true;
    }

    @Override
    @Transactional
    public void cancelUnclear(UUID cpOrderId, String reason) {
        lockStatus(cpOrderId);
        commands.setCancelStatus(cpOrderId, "UNKNOWN", null).ifPresent(command -> log.error(
                "The customer wants to cancel order {}, but we don't know if PP did it ({}). Please ask PP.",
                cpOrderId, reason));
    }

    /** Empty for an order we don't have. */
    private String lockStatus(UUID cpOrderId) {
        return commands.lockOrderStatus(cpOrderId).orElse("");
    }

    /** Whether we can save it: booking_ref is varchar(64), and PostgreSQL counts an emoji as one character, Java as two. */
    static boolean isBookingNumber(String ref) {
        return ref != null && !ref.isBlank() && ref.codePointCount(0, ref.length()) <= 64
                && ref.codePoints().noneMatch(Character::isISOControl);
    }

    static void reportMoneyByHand(UUID cpOrderId, String code) {
        log.error("PP refused the paid order {} with {}: return the money by hand, together with PP", cpOrderId, code);
    }

    private static void reportSecondAnswer(UUID cpOrderId, String difference) {
        log.error("PP gave a second, different answer for the paid order {}: {}. We keep the first one. Please ask PP.",
                cpOrderId, difference);
    }

    private void askAPerson(UUID cpOrderId, String reason, String reply) {
        commands.setStatus(cpOrderId, "UNKNOWN", null, reply);
        log.error("Order {} is paid, but we don't know if PP booked it ({}). Please ask PP.", cpOrderId, reason);
    }

    private String problemWith(UUID cpOrderId, BookingConfirmation booking) {
        if (!cpOrderId.equals(booking.cpOrderId())) {
            return "it names another order";
        }
        if (booking.paymentRef() == null || !commands.isPaidWith(cpOrderId, booking.paymentRef())) {
            return "it names another payment";
        }
        if (!isBookingNumber(booking.bookingRef())) {
            return "its booking number is missing, too long or has a control character";
        }
        // With a higher number we would later ignore PP's real outcome, because only newer versions count (#120).
        if (booking.version() != 1) {
            return "a new booking starts at version 1, not " + booking.version();
        }
        if (booking.inventory() == null || !commands.isForRooms(cpOrderId, booking.inventory().reserved())) {
            return "it doesn't hold the rooms the customer paid for";
        }
        return "PENDING_APPROVAL".equals(booking.bookingStatus()) ? null : "its status is not PENDING_APPROVAL";
    }
}
