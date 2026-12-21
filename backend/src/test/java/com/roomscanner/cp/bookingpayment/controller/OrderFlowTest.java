package com.roomscanner.cp.bookingpayment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.TestcontainersConfiguration;
import jakarta.persistence.EntityManager;
import java.security.Principal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code POST /orders} through the whole app: the partner stub, the dev Premium stub and the seeded database.
 * Rolled back after each test, so the seed's row counts (SeedDataTest) stay as planned.
 */
@SpringBootTest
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

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    @Test
    void standardCustomerGetsADraft() throws Exception {
        int before = draftsOf(A1);

        mvc.perform(order(A1, HARBORVIEW, "room-harborview-twin", 1, 2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.membershipAtQuote").value("STANDARD"))
                .andExpect(jsonPath("$.providerName").value("Harborview Hostel"))
                .andExpect(jsonPath("$.roomName").value("Single/Twin Bed"))
                .andExpect(jsonPath("$.nights").value(2))
                .andExpect(jsonPath("$.timeZone").value("Australia/Sydney"))
                .andExpect(jsonPath("$.price.discount.amount").value(0))
                .andExpect(jsonPath("$.price.total.amount").value(24_000))
                .andExpect(jsonPath("$.price.total.currency").value("AUD"));

        assertThat(draftsOf(A1)).isEqualTo(before + 1);
    }

    @Test
    void premiumCustomerGetsTheTenPercentPackage() throws Exception {
        mvc.perform(order(A2, BONDI, "room-bondi-double", 1, 2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.membershipAtQuote").value("PREMIUM"))
                .andExpect(jsonPath("$.price.subtotal.amount").value(49_000))
                .andExpect(jsonPath("$.price.discount.amount").value(4_900))
                .andExpect(jsonPath("$.price.total.amount").value(44_100));

        entities.flush();
        assertThat(jdbc.queryForObject("""
                SELECT discount_package_id FROM booking_order
                WHERE customer_id = ?::uuid AND status = 'DRAFT' AND quote_id LIKE 'qte_dev_%'
                """, String.class, A2)).isEqualTo("pkg_seed_p4_10");
    }

    @Test
    void soldOutRoomIs409() throws Exception {
        int before = draftsOf(A1);

        mvc.perform(order(A1, SAIGON, "room-last-one", 2, 2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABILITY"));

        assertThat(draftsOf(A1)).isEqualTo(before);
    }

    @Test
    void invalidBodyIs400() throws Exception {
        mvc.perform(order(A1, HARBORVIEW, "room-harborview-twin", 0, 2))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("quantity"));
    }

    @Test
    void noCustomerIs401() throws Exception {
        // Not from this computer, so the dev customer filter does not sign anyone in.
        mvc.perform(order(null, HARBORVIEW, "room-harborview-twin", 1, 2).with(request -> {
                    request.setRemoteAddr("10.0.0.1");
                    return request;
                }))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
    }

    private static MockHttpServletRequestBuilder order(String customerId, String providerId, String roomId,
            int quantity, int adults) {
        LocalDate checkIn = LocalDate.now().plusDays(30);
        MockHttpServletRequestBuilder request = post("/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"providerId":"%s","roomId":"%s","checkIn":"%s","checkOut":"%s",
                         "quantity":%d,"adults":%d,"children":0}
                        """.formatted(providerId, roomId, checkIn, checkIn.plusDays(2), quantity, adults));
        if (customerId != null) {
            Principal customer = () -> customerId;
            request.principal(customer);
        }
        return request;
    }

    private int draftsOf(String customerId) {
        // The test's own transaction keeps JPA's insert in memory until a flush; SQL reads only see flushed rows.
        entities.flush();
        return jdbc.queryForObject("SELECT count(*) FROM booking_order WHERE customer_id = ?::uuid AND status = 'DRAFT'",
                Integer.class, customerId);
    }
}
