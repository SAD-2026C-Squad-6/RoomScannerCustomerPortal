package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.BookingCommandRepository;
import com.roomscanner.cp.shared.partner.BookingReplies;
import com.roomscanner.cp.shared.partner.PartnerClient.BookingConfirmation;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Applies PP's answer to a paid order (contract 7c). The first real answer, accepted or refused, stays. Until then the
 * order is open, also after we stopped asking: the customer has paid, so PP's answer counts whenever it comes. The
 * notice to the customer and the money back come with PP's outcome messages (#120).
 */
@Service
class BookingAnswers implements BookingReplies {

    private static final Logger log = LoggerFactory.getLogger(BookingAnswers.class);
    private static final Set<String> OPEN = Set.of("SENT", "UNKNOWN");

    /** PP gives the money back by itself. */
    private static final Set<String> REFUSALS =
            Set.of("INSUFFICIENT_AVAILABILITY", "AMOUNT_MISMATCH", "QUOTE_EXPIRED");
    /** Should never happen after a payment. The two teams return the money by hand (agreed 3 Dec). */
    private static final Set<String> MONEY_BY_HAND = Set.of("NOT_FOUND", "INVALID_REQUEST");

    private final BookingCommandRepository commands;
    private final ObjectMapper json;

    BookingAnswers(BookingCommandRepository commands, ObjectMapper json) {
        this.commands = commands;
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
            return;
        }
        if (MONEY_BY_HAND.contains(code)) {
            log.error("PP refused the paid order {} with {}: return the money by hand, together with PP", cpOrderId, code);
        } else if (REFUSALS.contains(code)) {
            log.info("PP refused order {}: {}", cpOrderId, code);
        } else {
            askAPerson(cpOrderId, "PP answered with an unknown error code, " + code, null);
            return;
        }
        commands.setStatus(cpOrderId, "REJECTED", code, null);
    }

    @Override
    @Transactional
    public void unclear(UUID cpOrderId, String reason) {
        if (OPEN.contains(lockStatus(cpOrderId))) {
            askAPerson(cpOrderId, reason, null);
        }
    }

    /** Empty for an order we don't have. */
    private String lockStatus(UUID cpOrderId) {
        return commands.lockOrderStatus(cpOrderId).orElse("");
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
        String ref = booking.bookingRef();
        if (ref == null || ref.isBlank() || ref.length() > 64) {
            return "its booking number is missing or too long";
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
