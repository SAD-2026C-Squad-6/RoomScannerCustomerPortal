package com.roomscanner.cp.eventnotification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.api.NotificationKind;
import com.roomscanner.cp.eventnotification.api.NotificationView;
import com.roomscanner.cp.premium.api.PremiumApi;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Saving notices on a real PostgreSQL (#35 §4, §7 and §9): one row per channel, one outbox row each, never twice, and
 * nothing when the caller's transaction is rolled back.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class NotificationSavingTest {

    private static final UUID A2 = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final LocalDate ACTIVE_TO = LocalDate.parse("2028-03-20");

    @Autowired
    NotificationService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @MockitoBean
    PremiumApi premium;

    private UUID subscription;

    @BeforeEach
    void insertCustomerAndSubscription() {
        subscription = insertCustomerWithSubscription(A2, "a2@example.com", "412345602");
        given(premium.isActivePremium(any(), any())).willReturn(false);
    }

    @Test
    void premiumActivatedSavesOneInboxNoticeAndQueuesIt() {
        service.notifyPremiumActivated(A2, subscription, ACTIVE_TO);

        List<Map<String, Object>> rows = notices(subscription);
        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.get("channel")).isEqualTo("IN_APP");
            assertThat(row.get("delivery_status")).isEqualTo("PENDING");
            assertThat(row.get("published_at")).isNotNull();
            assertThat(row.get("dedupe_key")).isEqualTo(A2 + ":IN_APP:PREMIUM_ACTIVATED:" + subscription);
        });
        assertThat(outboxTypes(subscription)).containsExactly("SEND_IN_APP");

        NotificationView notice = service.list(A2, false, null).items().get(0);
        assertThat(notice.kind()).isEqualTo(NotificationKind.SUBSCRIPTION);
        assertThat(notice.title()).isEqualTo("Your Premium membership is active");
        assertThat(notice.body()).contains("20 Mar 2028");
        assertThat(notice.subscription().activeTo()).isEqualTo(ACTIVE_TO);
    }

    @Test
    void premiumExpiredSavesAnInboxNoticeAndAnUnpublishedEmailRow() {
        service.notifyPremiumExpired(A2, subscription, ACTIVE_TO);

        assertThat(notices(subscription)).extracting(row -> row.get("channel"))
                .containsExactlyInAnyOrder("IN_APP", "EMAIL");
        assertThat(jdbc.queryForObject("""
                SELECT published_at IS NULL AND content_snapshot -> 'email' ->> 'endedOn' = '2028-03-20'
                  FROM notification WHERE subscription_id = ? AND channel = 'EMAIL'
                """, Boolean.class, subscription)).isTrue();
        assertThat(outboxTypes(subscription)).containsExactlyInAnyOrder("SEND_IN_APP", "SEND_EMAIL");
        assertThat(service.list(A2, false, null).items()).hasSize(1);
    }

    @Test
    void theSameCallTwiceSavesAndQueuesEveryRowOnce() {
        service.notifyPremiumExpired(A2, subscription, ACTIVE_TO);
        service.notifyPremiumExpired(A2, subscription, ACTIVE_TO);
        service.notifyPremiumActivated(A2, subscription, ACTIVE_TO);
        service.notifyPremiumActivated(A2, subscription, ACTIVE_TO);

        assertThat(notices(subscription)).hasSize(3);
        assertThat(outboxTypes(subscription)).hasSize(3);
    }

    @Test
    void aRolledBackCallerLeavesNoNotice() {
        // Its own transaction, so it can be rolled back while this test's transaction stays open.
        TransactionTemplate caller = new TransactionTemplate(transactions);
        caller.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        UUID other = UUID.fromString("10000000-0000-4000-8000-000000000008");

        UUID otherSubscription = caller.execute(status -> {
            UUID saved = insertCustomerWithSubscription(other, "other@example.com", "412345608");
            service.notifyPremiumExpired(other, saved, ACTIVE_TO);
            assertThat(notices(saved)).hasSize(2);
            status.setRollbackOnly(); // e.g. the caller's own update failed after asking for the notice
            return saved;
        });

        assertThat(notices(otherSubscription)).isEmpty();
        assertThat(outboxTypes(otherSubscription)).isEmpty();
    }

    private UUID insertCustomerWithSubscription(UUID id, String email, String phone) {
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, ?, '+61', ?, 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, id, email, phone);
        jdbc.update("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', DATE '2000-01-01')",
                id);
        return jdbc.queryForObject("""
                INSERT INTO premium_subscription (customer_id, purchase_key, amount_minor, currency, purchase_status)
                VALUES (?, gen_random_uuid(), 10000, 'USD', 'PENDING_PAYMENT') RETURNING subscription_id
                """, UUID.class, id);
    }

    private List<Map<String, Object>> notices(UUID subscriptionId) {
        return jdbc.queryForList("SELECT * FROM notification WHERE subscription_id = ?", subscriptionId);
    }

    private List<String> outboxTypes(UUID subscriptionId) {
        return jdbc.queryForList("""
                SELECT o.event_type FROM core_outbox o
                  JOIN notification n ON o.aggregate_type = 'NOTIFICATION' AND o.aggregate_key = n.notification_id::text
                 WHERE n.subscription_id = ?
                """, String.class, subscriptionId);
    }
}
