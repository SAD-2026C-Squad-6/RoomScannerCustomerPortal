package com.roomscanner.cp.bookingpayment.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.TestcontainersConfiguration;
import java.security.Principal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** My Bookings and one order, read from the seed (#30, docs/data/32-seed-data-plan.md): Liv's B1 to B12. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class BookingReadFlowTest {

    private static final Principal LIV = () -> "10000000-0000-4000-8000-000000000001";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void myBookingsPutsEverySeededBookingInItsGroup() throws Exception {
        mvc.perform(get("/bookings/me").principal(LIV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingActive[*].orderId").value(containsInAnyOrder(b(2), b(3), b(4), b(6), b(7))))
                // No review module yet, so every finished confirmed stay waits for a review.
                .andExpect(jsonPath("$.notReviewed[*].orderId").value(containsInAnyOrder(b(8), b(9), b(10))))
                .andExpect(jsonPath("$.past[*].orderId").value(containsInAnyOrder(b(5), b(11), b(12))))
                .andExpect(jsonPath("$.pendingActive[?(@.orderId == '%s')].status".formatted(b(2)))
                        .value("AWAITING_PP"))
                .andExpect(jsonPath("$.pendingActive[?(@.orderId == '%s')].status".formatted(b(6)))
                        .value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.pendingActive[?(@.orderId == '%s')].providerName".formatted(b(7)))
                        .value("Yarra Laneway Inn"))
                .andExpect(jsonPath("$.past[?(@.orderId == '%s')].returnPayoutStatus".formatted(b(5)))
                        .value("PENDING"))
                .andExpect(jsonPath("$.past[?(@.orderId == '%s')].returnPayoutStatus".formatted(b(12)))
                        .value("FAILED"))
                .andExpect(jsonPath("$.past[?(@.orderId == '%s')].status".formatted(b(12))).value("CANCELLED"))
                .andExpect(jsonPath("$..reviewId").value(everyItem(nullValue())));
    }

    @Test
    void theDraftWithTheDeclinedCardShowsWhy() throws Exception {
        mvc.perform(get("/orders/" + b(1)).principal(LIV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.paymentStatus").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("card_declined: insufficient_funds"))
                .andExpect(jsonPath("$.bookingRef").value(nullValue()))
                .andExpect(jsonPath("$.expiresAt").exists());
    }

    @Test
    void aConfirmedOrderShowsItsBooking() throws Exception {
        mvc.perform(get("/orders/" + b(7)).principal(LIV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.bookingRef").value("bkg_seed_b07"))
                .andExpect(jsonPath("$.paymentStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.failureReason").value(nullValue()))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.total.currency").value("AUD"));
    }

    @Test
    void someoneElsesOrderIsNotFound() throws Exception {
        // B13 belongs to A2.
        mvc.perform(get("/orders/" + b(13)).principal(LIV))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void anIdThatIsNotAUuidIsNotFound() throws Exception {
        mvc.perform(get("/orders/not-a-uuid").principal(LIV))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    private static String b(int n) {
        return "40000000-0000-4000-8000-%012d".formatted(n);
    }

    // Contract 7h: cancellationStatus comes from the order's latest CANCEL command (7f and 7j).
    @Test
    void aCancellationPpAcceptedShowsTheCancelledBookingAndNoOpenCancellation() throws Exception {
        // B11: the customer cancelled and PP accepted (seed command C111).
        mvc.perform(get("/orders/" + b(11)).principal(LIV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationStatus").hasJsonPath())
                .andExpect(jsonPath("$.cancellationStatus").value(nullValue()));
        mvc.perform(get("/bookings/me").principal(LIV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.past[?(@.orderId == '" + b(11) + "')].cancellationStatus", contains(nullValue())));
    }

    @Test
    @Transactional // the commands below are rolled back
    void aCancellationPpRefusedShowsAsRejectedAndTheBookingKeepsItsStatus() throws Exception {
        cancelCommand(7, "REJECTED", "1 day");
        mvc.perform(get("/orders/" + b(7)).principal(LIV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.cancellationStatus").value("REJECTED"));
    }

    @Test
    @Transactional
    void theLatestCancelCommandCountsAndAWaitingOneShowsAsRequested() throws Exception {
        cancelCommand(7, "REJECTED", "1 day");
        cancelCommand(7, "SENT", "0 seconds");
        mvc.perform(get("/orders/" + b(7)).principal(LIV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellationStatus").value("REQUESTED"));
        mvc.perform(get("/bookings/me").principal(LIV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingActive[?(@.orderId == '" + b(7) + "')].cancellationStatus",
                        contains("REQUESTED")));
    }

    private void cancelCommand(int booking, String status, String ago) {
        jdbc.update("INSERT INTO booking_command (order_id, kind, status, created_at) "
                + "VALUES (?::uuid, 'CANCEL', ?, now() - ?::interval)", b(booking), status, ago);
    }
}
