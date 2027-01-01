package com.roomscanner.cp.bookingpayment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.bookingpayment.PaymentTestBase;
import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.security.SeedBrowser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/** {@code POST /orders/{id}/cancel} through the whole security chain, with the seed's confirmed booking B7. */
class CancelFlowTest extends PaymentTestBase {

    private static final String B7 = "40000000-0000-4000-8000-000000000007";
    private static final String CANCEL_B7 = "/orders/" + B7 + "/cancel";

    @Autowired MockMvc mvc;
    @Autowired @Qualifier(RedisConfig.AUTH) StringRedisTemplate authRedis;
    @Autowired ObjectMapper json;

    @AfterEach
    void b7IsNotCancelled() {
        jdbc.update("DELETE FROM booking_command WHERE order_id = ?::uuid AND kind = 'CANCEL'", B7);
    }

    @Test
    void theAnswerIsTheContracts() throws Exception {
        SeedBrowser liv = liv();
        mvc.perform(liv.post(CANCEL_B7).content("{\"reason\":\"Change of plans\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$.orderId").value(B7))
                .andExpect(jsonPath("$.bookingRef").value("bkg_seed_b07"))
                .andExpect(jsonPath("$.cancellationStatus").value("REQUESTED"));
        assertThat(partner.cancels).singleElement().satisfies(c -> assertThat(c.reason()).isEqualTo("Change of plans"));

        mvc.perform(liv.get("/orders/" + B7)).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.cancellationStatus").value("REQUESTED"));
        mvc.perform(liv.post(CANCEL_B7).content("{\"reason\":null}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_CANCELLABLE"));
    }

    @Test
    void theReasonIsOptionalAndHasAtMost500Characters() throws Exception {
        SeedBrowser liv = liv();
        mvc.perform(liv.post(CANCEL_B7).content("{\"reason\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("reason"));
        assertThat(partner.cancels).isEmpty();
        mvc.perform(liv.post(CANCEL_B7)).andExpect(status().isAccepted()); // no body at all
    }

    @Test
    void errorsHaveTheContractsCodes() throws Exception {
        SeedBrowser liv = liv();
        mvc.perform(liv.post("/orders/nonsense/cancel").content("{}")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        // B8: confirmed, but the stay is over.
        mvc.perform(liv.post("/orders/40000000-0000-4000-8000-000000000008/cancel").content("{}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CANCELLATION_WINDOW_CLOSED"));
        mvc.perform(SeedBrowser.anonymous(mvc).post(CANCEL_B7).content("{}")).andExpect(status().isUnauthorized());
    }

    private SeedBrowser liv() throws Exception {
        return SeedBrowser.signIn(mvc, authRedis, json, "liv.parker@example.com");
    }
}
