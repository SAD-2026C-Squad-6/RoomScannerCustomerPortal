package com.roomscanner.cp.bookingpayment.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.bookingpayment.PaymentTestBase;
import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.security.SeedBrowser;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/** {@code POST /payments} through the whole security chain, and what the order shows afterwards. */
class PaymentFlowTest extends PaymentTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    @Qualifier(RedisConfig.AUTH)
    StringRedisTemplate authRedis;

    @Autowired
    ObjectMapper json;

    @Test
    void aSignedInCustomerGetsThePaymentPage() throws Exception {
        SeedBrowser liv = liv();
        UUID key = UUID.randomUUID();
        mvc.perform(liv.post("/payments").header("Idempotency-Key", key).content(body(order)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value(order.toString()))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.amount.amount").value(12_600))
                .andExpect(jsonPath("$.amount.currency").value("USD"))
                .andExpect(jsonPath("$.checkoutUrl").value("https://stripe.example/cs_test_" + key))
                .andExpect(jsonPath("$.checkoutExpiresAt").isNotEmpty());

        mvc.perform(liv.get("/orders/" + order)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.failureReason").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-a-uuid"})
    void aMissingOrMalformedKeyIs400(String key) throws Exception {
        mvc.perform(liv().post("/payments").header("Idempotency-Key", key).content(body(order)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("Idempotency-Key"));
        mvc.perform(liv().post("/payments").content(body(order))).andExpect(status().isBadRequest());
    }

    @Test
    void aMissingOrderIdIs400() throws Exception {
        mvc.perform(liv().post("/payments").header("Idempotency-Key", UUID.randomUUID()).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("orderId"));
    }

    @Test
    void nobodySignedInIs401() throws Exception {
        mvc.perform(SeedBrowser.anonymous(mvc).post("/payments").header("Idempotency-Key", UUID.randomUUID())
                        .content(body(order)))
                .andExpect(status().isUnauthorized());
    }

    private SeedBrowser liv() throws Exception {
        return SeedBrowser.signIn(mvc, authRedis, json, "liv.parker@example.com");
    }

    private static String body(UUID orderId) {
        return "{\"orderId\":\"" + orderId + "\"}";
    }
}
