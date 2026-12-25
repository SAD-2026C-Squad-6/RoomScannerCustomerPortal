package com.roomscanner.cp.eventnotification.repository;

import com.roomscanner.cp.eventnotification.api.SuggestedProvider;
import com.roomscanner.cp.shared.dto.ProviderType;
import com.roomscanner.cp.shared.dto.RoomType;
import com.roomscanner.cp.shared.money.Money;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Data access for {@code notification} and {@code notification_suggestion}. Only the notification service uses it. */
@Repository
public class NotificationRepository {

    /** One inbox row before it becomes a {@code NotificationView}: the details are still the saved JSON text. */
    public record InboxRow(UUID notificationId, String kind, Instant createdAt, Instant readAt, String contentSnapshot) {
    }

    /**
     * A notice to save, one row per channel. Exactly one of {@code eventId}, {@code orderId} and {@code subscriptionId}
     * is set, the one that {@code kind} names; {@code favoriteId} and {@code eventVersion} only for an event notice.
     *
     * @param contentSnapshot the title, text and details as JSON text
     */
    public record NewNotice(UUID customerId, String kind, UUID eventId, UUID orderId, UUID subscriptionId,
            UUID favoriteId, Long eventVersion, String channel, String contentSnapshot, String dedupeKey) {
    }

    // The notices a customer may see in the inbox (#35 §7). Event notices only while Premium is active.
    private static final String VISIBLE = """
            customer_id = :customerId AND channel = 'IN_APP' AND published_at IS NOT NULL
            AND (:withEvents OR kind <> 'EVENT') AND (NOT :unreadOnly OR read_at IS NULL)
            """;

    private final JdbcClient jdbc;

    public NotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Up to {@code limit} visible notices, newest first. With {@code afterCreatedAt} and {@code afterId}, only the ones
     * that come after that notice in this order (the next page); both null for the first page.
     */
    public List<InboxRow> findPage(UUID customerId, boolean unreadOnly, boolean withEvents,
            Instant afterCreatedAt, UUID afterId, int limit) {
        String after = afterId == null ? "" : "AND (created_at, notification_id) < (:afterCreatedAt, :afterId)";
        JdbcClient.StatementSpec query = jdbc.sql("""
                SELECT notification_id, kind, created_at, read_at, content_snapshot::text AS content_snapshot
                  FROM notification
                 WHERE %s %s
                 ORDER BY created_at DESC, notification_id DESC
                 LIMIT :limit
                """.formatted(VISIBLE, after))
                .param("customerId", customerId).param("unreadOnly", unreadOnly).param("withEvents", withEvents)
                .param("limit", limit);
        if (afterId != null) {
            query = query.param("afterCreatedAt", afterCreatedAt.atOffset(ZoneOffset.UTC)).param("afterId", afterId);
        }
        return query.query(NotificationRepository::inboxRow).list();
    }

    /** One notice as the inbox would read it, any channel; empty for an unknown ID. For sending. */
    public Optional<InboxRow> findInboxRow(UUID notificationId) {
        return jdbc.sql("""
                SELECT notification_id, kind, created_at, read_at, content_snapshot::text AS content_snapshot
                  FROM notification WHERE notification_id = :id
                """)
                .param("id", notificationId).query(NotificationRepository::inboxRow).optional();
    }

    private static InboxRow inboxRow(ResultSet rs, int rowNum) throws SQLException {
        return new InboxRow(rs.getObject("notification_id", UUID.class), rs.getString("kind"),
                instant(rs, "created_at"), instant(rs, "read_at"), rs.getString("content_snapshot"));
    }

    /**
     * One outbox row waiting to send a notice.
     *
     * @param attempts how many times sending already failed
     */
    public record OutboxJob(UUID messageId, UUID notificationId, String eventType, int attempts) {
    }

    /**
     * Takes the oldest due notification outbox row and locks it until the end of the transaction. {@code SKIP LOCKED}:
     * a row another sender is working on is passed over, so no notice is sent twice at the same time.
     */
    public Optional<OutboxJob> claimDueJob(List<String> eventTypes) {
        return jdbc.sql("""
                SELECT message_id, aggregate_key, event_type, attempt_count FROM core_outbox
                 WHERE aggregate_type = 'NOTIFICATION' AND event_type IN (:eventTypes)
                   AND delivered_at IS NULL AND available_at <= now()
                 ORDER BY available_at
                 LIMIT 1
                 FOR UPDATE SKIP LOCKED
                """)
                .param("eventTypes", eventTypes)
                .query((rs, n) -> new OutboxJob(rs.getObject("message_id", UUID.class),
                        UUID.fromString(rs.getString("aggregate_key")), rs.getString("event_type"),
                        rs.getInt("attempt_count")))
                .optional();
    }

    /**
     * Locks the row again after its transaction was undone, to count the failed attempt. False when another sender has
     * it, closed it or already counted an attempt.
     */
    public boolean lockForRetry(OutboxJob job) {
        return jdbc.sql("""
                SELECT message_id FROM core_outbox
                 WHERE message_id = :messageId AND delivered_at IS NULL AND attempt_count = :attempts
                   FOR UPDATE SKIP LOCKED
                """)
                .param("messageId", job.messageId()).param("attempts", job.attempts())
                .query(UUID.class).optional().isPresent();
    }

    /**
     * The end of a job: the notice gets its final {@code delivery_status} (SENT, SUPPRESSED or FAILED) and the outbox
     * row is closed. {@code error} is null unless it failed.
     */
    public void finishJob(OutboxJob job, String deliveryStatus, String error) {
        jdbc.sql("""
                UPDATE notification SET delivery_status = :status,
                       delivered_at = CASE WHEN CAST(:status AS text) = 'SENT' THEN now() END
                 WHERE notification_id = :id
                """)
                .param("status", deliveryStatus).param("id", job.notificationId()).update();
        jdbc.sql("""
                UPDATE core_outbox SET delivered_at = now(), last_error = CAST(:error AS text),
                       attempt_count = attempt_count + CASE WHEN CAST(:error AS text) IS NULL THEN 0 ELSE 1 END
                 WHERE message_id = :messageId
                """)
                .param("error", error).param("messageId", job.messageId()).update();
    }

    /**
     * Sending failed but may work later: count the attempt and try again after {@code delaySeconds}. The wait starts
     * when it failed ({@code clock_timestamp()}), not when the transaction started ({@code now()}): a slow failure
     * still waits the full time (Minh, PR #111).
     */
    public void retryJobLater(OutboxJob job, int delaySeconds, String error) {
        jdbc.sql("""
                UPDATE core_outbox SET attempt_count = attempt_count + 1, last_error = :error,
                       available_at = clock_timestamp() + make_interval(secs => CAST(:delay AS double precision))
                 WHERE message_id = :messageId
                """)
                .param("error", error).param("delay", delaySeconds).param("messageId", job.messageId()).update();
    }

    /** How many notices {@link #findPage} would show over all pages. */
    public long count(UUID customerId, boolean unreadOnly, boolean withEvents) {
        return jdbc.sql("SELECT count(*) FROM notification WHERE " + VISIBLE)
                .param("customerId", customerId).param("unreadOnly", unreadOnly).param("withEvents", withEvents)
                .query(Long.class).single();
    }

    /**
     * Marks the notice as read if the customer may see it. A notice already read keeps its first time. False when no
     * visible notice has this ID: unknown, another customer's, an email row, or an event notice hidden without Premium.
     */
    public boolean markRead(UUID customerId, UUID notificationId, boolean withEvents) {
        return jdbc.sql("UPDATE notification SET read_at = COALESCE(read_at, now()) WHERE notification_id = :id AND "
                        + VISIBLE)
                .param("id", notificationId).param("customerId", customerId).param("unreadOnly", false)
                .param("withEvents", withEvents).update() == 1;
    }

    /**
     * Saves the notice unless one with the same {@code dedupe_key} exists, and returns its new ID; empty when it
     * existed. {@code ON CONFLICT DO NOTHING}, because a failed insert would cancel the caller's whole transaction.
     * An in-app notice is published at once; an email row never is (#35 §7).
     */
    public Optional<UUID> insertIfNew(NewNotice notice) {
        return jdbc.sql("""
                INSERT INTO notification (customer_id, kind, event_id, order_id, subscription_id, favorite_instance_id,
                                          event_version, channel, content_snapshot, dedupe_key, published_at)
                VALUES (:customerId, :kind, CAST(:eventId AS uuid), CAST(:orderId AS uuid),
                        CAST(:subscriptionId AS uuid), CAST(:favoriteId AS uuid), CAST(:eventVersion AS bigint),
                        :channel, CAST(:snapshot AS jsonb), :dedupeKey,
                        CASE WHEN CAST(:channel AS text) = 'IN_APP' THEN now() END)
                ON CONFLICT (dedupe_key) DO NOTHING
                RETURNING notification_id
                """)
                .param("customerId", notice.customerId()).param("kind", notice.kind())
                .param("eventId", notice.eventId()).param("orderId", notice.orderId())
                .param("subscriptionId", notice.subscriptionId()).param("favoriteId", notice.favoriteId())
                .param("eventVersion", notice.eventVersion()).param("channel", notice.channel())
                .param("snapshot", notice.contentSnapshot()).param("dedupeKey", notice.dedupeKey())
                .query(UUID.class).optional();
    }

    /**
     * Queues the notice for sending: one {@code core_outbox} row, {@code SEND_IN_APP} or {@code SEND_EMAIL}, read by
     * {@code deliverPending} after the commit.
     */
    public void insertOutbox(UUID notificationId, String eventType) {
        jdbc.sql("""
                INSERT INTO core_outbox (aggregate_type, aggregate_key, aggregate_version, event_type, payload)
                VALUES ('NOTIFICATION', CAST(:id AS text), 1, :eventType,
                        jsonb_build_object('notificationId', CAST(:id AS text)))
                """)
                .param("id", notificationId.toString()).param("eventType", eventType).update();
    }

    /** Saves one suggested place to stay of an event notice; {@code rank} 1 is the best. */
    public void insertSuggestion(UUID notificationId, int rank, SuggestedProvider provider) {
        jdbc.sql("""
                INSERT INTO notification_suggestion (notification_id, rank, provider_id, provider_name, provider_type,
                                                     room_name, room_type, logo_url, overall_rating,
                                                     nightly_amount_minor, currency)
                VALUES (:id, :rank, :providerId, :name, :type, :roomName, :roomType, :logoUrl, :rating, :amount, :currency)
                """)
                .param("id", notificationId).param("rank", rank).param("providerId", provider.providerId())
                .param("name", provider.name()).param("type", provider.type().name())
                .param("roomName", provider.roomName())
                .param("roomType", provider.roomType() == null ? null : provider.roomType().name())
                .param("logoUrl", provider.logoUrl()).param("rating", provider.overallRating())
                .param("amount", provider.pricePerNight().amount())
                .param("currency", provider.pricePerNight().currency())
                .update();
    }

    /** Who a notice belongs to and, for an event notice, which favourite and event version it was made for. */
    public record PushSubject(UUID customerId, String kind, UUID favoriteId, Long eventVersion) {
    }

    /** The notice's owner and event source, for the push check; empty for an unknown ID. */
    public Optional<PushSubject> findPushSubject(UUID notificationId) {
        return jdbc.sql("""
                SELECT customer_id, kind, favorite_instance_id, event_version FROM notification
                 WHERE notification_id = :id
                """)
                .param("id", notificationId)
                .query((rs, n) -> new PushSubject(rs.getObject("customer_id", UUID.class), rs.getString("kind"),
                        rs.getObject("favorite_instance_id", UUID.class), rs.getObject("event_version", Long.class)))
                .optional();
    }

    /** Whether the currency is one we know (the {@code currency} table). */
    public boolean isKnownCurrency(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM currency WHERE code = :code)")
                .param("code", code).query(Boolean.class).single();
    }

    /** The suggested places to stay of these notices, best rank first, in one query for the whole page. */
    public Map<UUID, List<SuggestedProvider>> findSuggestions(Collection<UUID> notificationIds) {
        Map<UUID, List<SuggestedProvider>> byNotice = new HashMap<>();
        if (notificationIds.isEmpty()) {
            return byNotice;
        }
        jdbc.sql("SELECT * FROM notification_suggestion WHERE notification_id IN (:ids) ORDER BY rank")
                .param("ids", notificationIds)
                .query(rs -> {
                    String roomType = rs.getString("room_type");
                    SuggestedProvider provider = new SuggestedProvider(rs.getString("provider_id"),
                            rs.getString("provider_name"), rs.getString("logo_url"),
                            ProviderType.valueOf(rs.getString("provider_type")), rs.getBigDecimal("overall_rating"),
                            new Money(rs.getLong("nightly_amount_minor"), rs.getString("currency")),
                            rs.getString("room_name"), roomType == null ? null : RoomType.valueOf(roomType));
                    byNotice.computeIfAbsent(rs.getObject("notification_id", UUID.class), id -> new ArrayList<>())
                            .add(provider);
                });
        return byNotice;
    }

    // The PostgreSQL driver reads timestamptz as OffsetDateTime, not Instant. Null stays null.
    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
