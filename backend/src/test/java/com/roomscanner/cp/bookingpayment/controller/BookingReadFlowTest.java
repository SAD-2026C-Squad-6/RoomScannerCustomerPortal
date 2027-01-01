package com.roomscanner.cp.bookingpayment.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.review.api.BookingReviewLookupDto;
import com.roomscanner.cp.review.api.BookingReviewQuery;
import com.roomscanner.cp.review.api.BookingReviewReadApi;
import com.roomscanner.cp.review.api.ReviewReadErrorCode;
import com.roomscanner.cp.review.api.ReviewReadException;
import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.security.SeedBrowser;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * My Bookings and one order, read from the seed (#30, docs/data/32-seed-data-plan.md): Liv's B1 to B12.
 * Liv signs in for real (#82); the loopback dev customer is off.
 */
@SpringBootTest(properties = "cp.dev-customer.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class BookingReadFlowTest {


    @DynamicPropertySource
    static void authRedis(DynamicPropertyRegistry properties) {
        SeedBrowser.useTestRedis(properties);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    @Qualifier(RedisConfig.AUTH)
    StringRedisTemplate authRedis;

    @Autowired
    ObjectMapper json;

    // Knows no reviews, unless a test says so.
    @MockitoBean
    BookingReviewReadApi reviews;

    private SeedBrowser liv;

    @BeforeEach
    void signIn() throws Exception {
        liv = SeedBrowser.signIn(mvc, authRedis, json, "liv.parker@example.com");
    }

    @Test
    void myBookingsPutsEverySeededBookingInItsGroup() throws Exception {
        mvc.perform(liv.get("/bookings/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingActive[*].orderId").value(containsInAnyOrder(b(2), b(3), b(4), b(6), b(7))))
                // Review knows no review here, so every finished confirmed stay waits for one.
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
    void aReviewedStayIsInPastWithItsReview() throws Exception {
        UUID review = UUID.fromString("70000000-0000-4000-8000-000000000001");
        given(reviews.findActiveReviews(any())).willAnswer(call -> call.<BookingReviewQuery>getArgument(0).bookings()
                .stream().map(b -> new BookingReviewLookupDto(b.providerId(), b.bookingRef(),
                        "bkg_seed_b09".equals(b.bookingRef()) ? review : null)).toList());

        mvc.perform(liv.get("/bookings/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notReviewed[*].orderId").value(containsInAnyOrder(b(8), b(10))))
                .andExpect(jsonPath("$.past[*].orderId").value(containsInAnyOrder(b(5), b(9), b(11), b(12))))
                .andExpect(jsonPath("$.past[?(@.orderId == '%s')].reviewId".formatted(b(9)))
                        .value(review.toString()));
        mvc.perform(liv.get("/orders/" + b(9)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewId").value(review.toString()));
    }

    @Test
    void unreadableReviewsStopMyBookingsButNotAnOrderBeforeItsStay() throws Exception {
        given(reviews.findActiveReviews(any()))
                .willThrow(new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE));

        mvc.perform(liv.get("/bookings/me"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("REVIEW_READ_UNAVAILABLE"));
        mvc.perform(liv.get("/orders/" + b(7)))
                .andExpect(status().isOk());
    }

    @Test
    void theDraftWithTheDeclinedCardShowsWhy() throws Exception {
        mvc.perform(liv.get("/orders/" + b(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.paymentStatus").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("card_declined: insufficient_funds"))
                .andExpect(jsonPath("$.bookingRef").value(nullValue()))
                .andExpect(jsonPath("$.expiresAt").exists());
    }

    @Test
    void aConfirmedOrderShowsItsBooking() throws Exception {
        mvc.perform(liv.get("/orders/" + b(7)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.bookingRef").value("bkg_seed_b07"))
                .andExpect(jsonPath("$.paymentStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.failureReason").value(nullValue()))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.total.currency").value("USD"));
    }

    @Test
    void someoneElsesOrderIsNotFound() throws Exception {
        // B13 belongs to A2.
        mvc.perform(liv.get("/orders/" + b(13)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void nobodySignedInIs401() throws Exception {
        mvc.perform(SeedBrowser.anonymous(mvc).get("/bookings/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
        mvc.perform(SeedBrowser.anonymous(mvc).get("/orders/" + b(1)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anotherCustomerDoesNotSeeLivsBookings() throws Exception {
        SeedBrowser premium = SeedBrowser.signIn(mvc, authRedis, json, "premium@example.com");
        mvc.perform(premium.get("/orders/" + b(7)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        mvc.perform(premium.get("/bookings/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$..orderId").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(b(7)))));
    }

    @Test
    void anIdThatIsNotAUuidIsNotFound() throws Exception {
        mvc.perform(liv.get("/orders/not-a-uuid"))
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
        mvc.perform(liv.get("/orders/" + b(11)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationStatus").hasJsonPath())
                .andExpect(jsonPath("$.cancellationStatus").value(nullValue()));
        mvc.perform(liv.get("/bookings/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.past[?(@.orderId == '" + b(11) + "')].cancellationStatus", contains(nullValue())));
    }

    @Test
    @Transactional // the commands below are rolled back
    void aCancellationPpRefusedShowsAsRejectedAndTheBookingKeepsItsStatus() throws Exception {
        cancelCommand(7, "REJECTED", "1 day");
        mvc.perform(liv.get("/orders/" + b(7)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.cancellationStatus").value("REJECTED"));
    }

    @Test
    @Transactional
    void theLatestCancelCommandCountsAndAWaitingOneShowsAsRequested() throws Exception {
        cancelCommand(7, "REJECTED", "1 day");
        cancelCommand(7, "SENT", "0 seconds");
        mvc.perform(liv.get("/orders/" + b(7)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellationStatus").value("REQUESTED"));
        mvc.perform(liv.get("/bookings/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingActive[?(@.orderId == '" + b(7) + "')].cancellationStatus",
                        contains("REQUESTED")));
    }

    @Test
    @Transactional
    void aNewPaymentCountsOverAFailedOneFromTheSameMoment() throws Exception {
        jdbc.update("""
                INSERT INTO payment_attempt (payment_id, order_id, gateway, idempotency_key, amount_minor, currency,
                                             status, created_at)
                SELECT '00000000-0000-4000-8000-000000000001', order_id, gateway, gen_random_uuid(), amount_minor,
                       currency, 'CREATED', created_at
                  FROM payment_attempt WHERE order_id = ?::uuid
                """, b(1));
        mvc.perform(liv.get("/orders/" + b(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"));
    }

    private void cancelCommand(int booking, String status, String ago) {
        jdbc.update("INSERT INTO booking_command (order_id, kind, status, created_at) "
                + "VALUES (?::uuid, 'CANCEL', ?, now() - ?::interval)", b(booking), status, ago);
    }
}
