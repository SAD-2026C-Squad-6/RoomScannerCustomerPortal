package com.roomscanner.cp.bookingpayment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.security.SeedBrowser;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code POST /orders} through the whole app: real sign-in with CSRF and Origin (#82), the partner stub and the seeded
 * database. The loopback dev customer is off, so only a signed-in customer gets in.
 * Rolled back after each test, so the seed's row counts (SeedDataTest) stay as planned.
 */
@SpringBootTest(properties = "cp.dev-customer.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
@Transactional
class OrderFlowTest {

    private static final String A1 = "10000000-0000-4000-8000-000000000001"; // Liv, Standard
    private static final String A2 = "10000000-0000-4000-8000-000000000002"; // Premium
    private static final String HARBORVIEW = "a0000000-0000-4000-8000-000000000003";
    private static final String BONDI = "a0000000-0000-4000-8000-000000000004";
    private static final String SAIGON = "a0000000-0000-4000-8000-000000000001";
    private static final String HARBORVIEW_ROOM = "b0000000-0000-4000-8000-000000000003"; // 78.00 USD a night
    private static final String BONDI_ROOM = "b0000000-0000-4000-8000-000000000004"; // 160.00 USD a night
    private static final String LAST_ROOM = "b0000000-0000-4000-8000-000000000099"; // only one left

    @DynamicPropertySource
    static void authRedis(DynamicPropertyRegistry properties) {
        SeedBrowser.useTestRedis(properties);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    @Autowired
    @Qualifier(RedisConfig.AUTH)
    StringRedisTemplate authRedis;

    @Autowired
    ObjectMapper json;

    private SeedBrowser liv() throws Exception {
        return SeedBrowser.signIn(mvc, authRedis, json, "liv.parker@example.com");
    }

    private SeedBrowser premium() throws Exception {
        return SeedBrowser.signIn(mvc, authRedis, json, "premium@example.com");
    }

    @Test
    void standardCustomerGetsADraft() throws Exception {
        int before = draftsOf(A1);

        mvc.perform(liv().post("/orders").content(order(HARBORVIEW, HARBORVIEW_ROOM, 1, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.membershipAtQuote").value("STANDARD"))
                .andExpect(jsonPath("$.providerName").value("Harborview Hostel"))
                .andExpect(jsonPath("$.roomName").value("Single/Twin Bed"))
                .andExpect(jsonPath("$.nights").value(2))
                .andExpect(jsonPath("$.timeZone").value("Australia/Sydney"))
                .andExpect(jsonPath("$.price.discount.amount").value(0))
                .andExpect(jsonPath("$.price.total.amount").value(15_600))
                .andExpect(jsonPath("$.price.total.currency").value("USD"));

        assertThat(draftsOf(A1)).isEqualTo(before + 1);
        assertThat(jdbc.queryForObject("""
                SELECT guest_name FROM booking_order
                WHERE customer_id = ?::uuid AND status = 'DRAFT' AND quote_id LIKE 'qte_dev_%'
                """, String.class, A1)).isEqualTo("Trần Thị Lan");
    }

    @Test
    void premiumCustomerGetsTheTenPercentPackage() throws Exception {
        mvc.perform(premium().post("/orders").content(order(BONDI, BONDI_ROOM, 1, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.membershipAtQuote").value("PREMIUM"))
                .andExpect(jsonPath("$.price.subtotal.amount").value(32_000))
                .andExpect(jsonPath("$.price.discount.amount").value(3_200))
                .andExpect(jsonPath("$.price.total.amount").value(28_800));

        entities.flush();
        assertThat(jdbc.queryForObject("""
                SELECT discount_package_id FROM booking_order
                WHERE customer_id = ?::uuid AND status = 'DRAFT' AND quote_id LIKE 'qte_dev_%'
                """, String.class, A2)).isEqualTo("c0000000-0000-4000-8000-000000000004");
    }

    @Test
    void soldOutRoomIs409() throws Exception {
        int before = draftsOf(A1);

        mvc.perform(liv().post("/orders").content(order(SAIGON, LAST_ROOM, 2, 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABILITY"));

        assertThat(draftsOf(A1)).isEqualTo(before);
    }

    @Test
    void invalidBodyIs400() throws Exception {
        mvc.perform(liv().post("/orders").content(order(HARBORVIEW, HARBORVIEW_ROOM, 0, 2)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("quantity"));
    }

    /** Team 11's receptionist needs a name, and a zero character can't be saved. */
    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\"   \"", "\"12345\"", "\"Lan\\u0000Tran\"", "\"Lan\\nTran\"", "TOO_LONG"})
    void anOrderNeedsTheNameOfAGuest(String name) throws Exception {
        int before = draftsOf(A1);
        String json = "TOO_LONG".equals(name) ? '"' + "a".repeat(101) + '"' : name;

        mvc.perform(liv().post("/orders").content(order(HARBORVIEW, HARBORVIEW_ROOM, 1, 2)
                        .replace("\"Trần Thị Lan\"", json)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.length()").value(1))
                .andExpect(jsonPath("$.details[0].field").value("guestName"));

        assertThat(draftsOf(A1)).isEqualTo(before);
    }

    @Test
    void nobodySignedInIs401EvenWithAValidCsrfToken() throws Exception {
        mvc.perform(SeedBrowser.anonymous(mvc).post("/orders").content(order(HARBORVIEW, HARBORVIEW_ROOM, 1, 2)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
    }

    @Test
    void signedInWithoutCsrfIs403AndNothingIsSaved() throws Exception {
        SeedBrowser liv = liv();
        int before = draftsOf(A1);

        mvc.perform(liv.postWithoutCsrf("/orders").content(order(HARBORVIEW, HARBORVIEW_ROOM, 1, 2)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        assertThat(draftsOf(A1)).isEqualTo(before);
    }

    private static String order(String providerId, String roomId, int quantity, int adults) {
        LocalDate checkIn = LocalDate.now().plusDays(30);
        return """
                {"providerId":"%s","roomId":"%s","checkIn":"%s","checkOut":"%s",
                 "quantity":%d,"adults":%d,"children":0,"guestName":"Trần Thị Lan"}
                """.formatted(providerId, roomId, checkIn, checkIn.plusDays(2), quantity, adults);
    }

    private int draftsOf(String customerId) {
        // The test's own transaction keeps JPA's insert in memory until a flush; SQL reads only see flushed rows.
        entities.flush();
        return jdbc.queryForObject("SELECT count(*) FROM booking_order WHERE customer_id = ?::uuid AND status = 'DRAFT'",
                Integer.class, customerId);
    }
}
