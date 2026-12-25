package com.roomscanner.cp.premium.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.premium.dto.LastPurchase;
import com.roomscanner.cp.premium.dto.PurchaseResponse;
import com.roomscanner.cp.premium.dto.PurchaseStatus;
import com.roomscanner.cp.premium.dto.SubscriptionStatusResponse;
import com.roomscanner.cp.premium.service.PremiumInternalApi;
import com.roomscanner.cp.shared.money.Money;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The JSON of contract 5a, and the checks made before the service is called. */
@WebMvcTest(SubscriptionController.class)
class SubscriptionControllerTest {

    private static final UUID CUSTOMER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID SUBSCRIPTION = UUID.fromString("759f8c90-9a4f-5097-8b93-3f89ae106353");
    private static final UUID KEY = UUID.fromString("6f1c2a9e-1b7d-4c3e-9a51-2f0d8c7b4e10");
    private static final Principal USER = CUSTOMER::toString;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    PremiumInternalApi premium;

    @Test
    void statusHasTheContractShape() throws Exception {
        given(premium.statusOf(CUSTOMER)).willReturn(new SubscriptionStatusResponse(MembershipTier.PREMIUM,
                LocalDate.of(2026, 11, 21), LocalDate.of(2027, 11, 21), new Money(10_000, "USD"), "pay_1",
                new LastPurchase(SUBSCRIPTION, PurchaseStatus.PAID, null)));

        mvc.perform(get("/subscriptions/me").principal(USER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipTier").value("PREMIUM"))
                .andExpect(jsonPath("$.activeFrom").value("2026-11-21"))
                .andExpect(jsonPath("$.activeTo").value("2027-11-21"))
                .andExpect(jsonPath("$.pricePaid.amount").value(10_000))
                .andExpect(jsonPath("$.paymentRef").value("pay_1"))
                .andExpect(jsonPath("$.lastPurchase.subscriptionId").value(SUBSCRIPTION.toString()))
                .andExpect(jsonPath("$.lastPurchase.purchaseStatus").value("PAID"));
    }

    @Test
    void buyingAnswers201WithTheCheckoutPage() throws Exception {
        given(premium.startPurchase(CUSTOMER, KEY)).willReturn(new PurchaseResponse(SUBSCRIPTION,
                PurchaseStatus.PENDING_PAYMENT, "https://pay.example/1", Instant.parse("2026-11-21T09:30:00Z")));

        mvc.perform(post("/subscriptions").principal(USER).header("Idempotency-Key", KEY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.purchaseStatus").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.checkoutUrl").value("https://pay.example/1"))
                .andExpect(jsonPath("$.checkoutExpiresAt").value("2026-11-21T09:30:00Z"));
    }

    @Test
    void buyingNeedsAUuidAsIdempotencyKey() throws Exception {
        mvc.perform(post("/subscriptions").principal(USER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("Idempotency-Key"))
                .andExpect(jsonPath("$.details[0].issue").value("required"));
        mvc.perform(post("/subscriptions").principal(USER).header("Idempotency-Key", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].issue").value("invalid_format"));
    }

    @Test
    void nobodySignedInIsA401() throws Exception {
        mvc.perform(get("/subscriptions/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
    }
}
