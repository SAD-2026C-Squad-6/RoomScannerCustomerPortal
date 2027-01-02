package com.roomscanner.cp.bookingpayment;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.service.FakeGateway;
import com.roomscanner.cp.bookingpayment.service.FakePartner;
import com.roomscanner.cp.shared.security.SeedBrowser;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The whole app with the seed, a fake Stripe, a silent Team 11 and the timers off. These tests commit (payments use several short
 * transactions), so every row they add is removed again after each test.
 */
@SpringBootTest(properties = {"cp.dev-customer.enabled=false", "cp.payment.timers=false",
        "cp.notifications.delivery-timer=false", "cp.stripe.webhook-secret=" + PaymentTestBase.WEBHOOK_SECRET})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import({TestcontainersConfiguration.class, PaymentTestBase.FakeStripe.class})
public abstract class PaymentTestBase {

    public static final String WEBHOOK_SECRET = "whsec_test_only";
    protected static final UUID LIV = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @TestConfiguration(proxyBeanMethods = false)
    public static class FakeStripe {
        @Bean
        @Primary
        FakeGateway fakeGateway() {
            return new FakeGateway();
        }

        @Bean
        @Primary
        FakePartner fakePartner() {
            return new FakePartner();
        }
    }

    @DynamicPropertySource
    static void authRedis(DynamicPropertyRegistry properties) {
        SeedBrowser.useTestRedis(properties);
    }

    @Autowired
    protected FakeGateway stripe;

    @Autowired
    protected FakePartner partner;

    @Autowired
    protected JdbcTemplate jdbc;

    protected UUID order;

    @BeforeEach
    void aFreshDraft() {
        stripe.reset();
        partner.reset();
        order = draft(Duration.ofMinutes(15));
    }

    @AfterEach
    void removeOurRows() {
        jdbc.update("DELETE FROM notification WHERE subscription_id IN "
                + "(SELECT subscription_id FROM payment_attempt WHERE gateway_payment_ref LIKE 'pi_t_%')");
        jdbc.update("DELETE FROM core_outbox WHERE aggregate_key IN (SELECT notification_id::text FROM notification "
                + "JOIN booking_order USING (order_id) WHERE quote_id LIKE 'qte_t_%')");
        jdbc.update("DELETE FROM notification WHERE order_id IN "
                + "(SELECT order_id FROM booking_order WHERE quote_id LIKE 'qte_t_%')");
        jdbc.update("DELETE FROM return_payout WHERE payment_id IN (SELECT payment_id FROM payment_attempt "
                + "JOIN booking_order USING (order_id) WHERE quote_id LIKE 'qte_t_%')");
        jdbc.update("DELETE FROM inbox_message");
        jdbc.update("DELETE FROM booking_command WHERE order_id IN "
                + "(SELECT order_id FROM booking_order WHERE quote_id LIKE 'qte_t_%')");
        jdbc.update("DELETE FROM kafka_request"); // the seed has none
        jdbc.update("DELETE FROM booking_mirror WHERE order_id IN "
                + "(SELECT order_id FROM booking_order WHERE quote_id LIKE 'qte_t_%')");
        jdbc.update("DELETE FROM payment_attempt WHERE order_id IN "
                + "(SELECT order_id FROM booking_order WHERE quote_id LIKE 'qte_t_%')");
        jdbc.update("DELETE FROM booking_order WHERE quote_id LIKE 'qte_t_%'");
        jdbc.update("DELETE FROM payment_attempt WHERE subscription_id IN (SELECT subscription_id "
                + "FROM premium_subscription WHERE created_at > now() - interval '2 hours' AND customer_id = ?)", LIV);
        jdbc.update("DELETE FROM premium_subscription WHERE created_at > now() - interval '2 hours' "
                + "AND customer_id = ?", LIV);
    }

    /** A draft of Liv's for USD 126.00, copied from the seed's B1. */
    protected UUID draft(Duration quoteLeft) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO booking_order (order_id, customer_id, provider_id, room_id, quote_id, quote_expires_at,
                       check_in, check_out, property_time_zone, quantity, adults, children, membership_at_quote,
                       subtotal_minor, discount_minor, total_minor, currency, room_snapshot, status, guest_name)
                SELECT ?, customer_id, provider_id, room_id, ?, ?, check_in, check_out, property_time_zone, quantity,
                       adults, children, 'STANDARD', 12600, 0, 12600, 'USD', room_snapshot, 'DRAFT', 'Trần Thị Lan'
                  FROM booking_order WHERE order_id = '40000000-0000-4000-8000-000000000001'
                """, id, "qte_t_" + id.toString().substring(0, 20), utc(Instant.now().plus(quoteLeft)));
        return id;
    }

    protected UUID pendingPurchase(UUID purchaseKey) {
        return jdbc.queryForObject("""
                INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status)
                VALUES (?, ?, 10000, 'USD', 'PENDING_PAYMENT') RETURNING subscription_id
                """, UUID.class, LIV, purchaseKey);
    }

    protected void quoteEnded(UUID orderId) {
        jdbc.update("UPDATE booking_order SET quote_expires_at = now() - interval '1 second' WHERE order_id = ?", orderId);
        jdbc.update("UPDATE payment_attempt SET checkout_expires_at = now() - interval '1 second' "
                + "WHERE order_id = ? AND checkout_expires_at IS NOT NULL", orderId);
    }

    protected void createdMinutesAgo(UUID key, int minutes) {
        jdbc.update("UPDATE payment_attempt SET created_at = now() - make_interval(mins => ?) WHERE idempotency_key = ?",
                minutes, key);
    }

    protected String attempt(UUID key) {
        return jdbc.queryForObject("SELECT concat_ws(' | ', status, gateway_payment_ref, failure_reason) "
                + "FROM payment_attempt WHERE idempotency_key = ?", String.class, key);
    }

    protected String orderStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM booking_order WHERE order_id = ?", String.class, orderId);
    }

    protected String quoteOf(UUID orderId) {
        return jdbc.queryForObject("SELECT quote_id FROM booking_order WHERE order_id = ?", String.class, orderId);
    }

    protected int commands(UUID orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM booking_command WHERE order_id = ? AND kind = 'CREATE' "
                + "AND status = 'SENT'", Integer.class, orderId);
    }

    protected String purchase(UUID subscriptionId) {
        return jdbc.queryForObject("SELECT concat_ws(' | ', purchase_status, payment_ref, failure_reason) "
                + "FROM premium_subscription WHERE subscription_id = ?", String.class, subscriptionId);
    }

    protected static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
