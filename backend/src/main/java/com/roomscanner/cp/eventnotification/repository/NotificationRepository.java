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
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Data access for {@code notification} and {@code notification_suggestion}. Only the notification service uses it. */
@Repository
public class NotificationRepository {

    /** One inbox row before it becomes a {@code NotificationView}: the details are still the saved JSON text. */
    public record InboxRow(UUID notificationId, String kind, Instant createdAt, Instant readAt, String contentSnapshot) {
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
        return query.query((rs, n) -> new InboxRow(rs.getObject("notification_id", UUID.class), rs.getString("kind"),
                instant(rs, "created_at"), instant(rs, "read_at"), rs.getString("content_snapshot"))).list();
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
