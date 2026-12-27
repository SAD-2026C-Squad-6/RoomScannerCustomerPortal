package com.roomscanner.cp.eventnotification.repository;

import static com.roomscanner.cp.eventnotification.repository.EventSql.instant;
import static com.roomscanner.cp.eventnotification.repository.EventSql.utc;

import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Data access for {@code event_favorite}. Only the Events service uses it. */
@Repository
public class EventFavoriteRepository {

    private final JdbcClient jdbc;

    public EventFavoriteRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Saves the favourite; empty when the customer already has it, also when two clicks arrive at once. */
    public Optional<EventFavorite> insertIfAbsent(UUID customerId, UUID eventId, Instant createdAt, Instant notifyAt,
            long eventVersion) {
        return jdbc.sql("""
                INSERT INTO event_favorite (customer_id, event_id, created_at, notify_at, scheduled_event_version)
                VALUES (:customerId, :eventId, :createdAt, :notifyAt, :version)
                ON CONFLICT (customer_id, event_id) DO NOTHING RETURNING *
                """)
                .param("customerId", customerId).param("eventId", eventId)
                .param("createdAt", utc(createdAt)).param("notifyAt", utc(notifyAt)).param("version", eventVersion)
                .query(EventFavoriteRepository::row).optional();
    }

    public Optional<EventFavorite> find(UUID favoriteId) {
        return jdbc.sql("SELECT * FROM event_favorite WHERE favorite_id = :id")
                .param("id", favoriteId).query(EventFavoriteRepository::row).optional();
    }

    /** Keeps the favourite from being removed or rescheduled until the transaction ends; empty when it is gone. */
    public Optional<EventFavorite> findForUpdate(UUID favoriteId) {
        return jdbc.sql("SELECT * FROM event_favorite WHERE favorite_id = :id FOR UPDATE")
                .param("id", favoriteId).query(EventFavoriteRepository::row).optional();
    }

    public Optional<EventFavorite> find(UUID customerId, UUID eventId) {
        return jdbc.sql("SELECT * FROM event_favorite WHERE customer_id = :customerId AND event_id = :eventId")
                .param("customerId", customerId).param("eventId", eventId)
                .query(EventFavoriteRepository::row).optional();
    }

    public void delete(UUID customerId, UUID eventId) {
        jdbc.sql("DELETE FROM event_favorite WHERE customer_id = :customerId AND event_id = :eventId")
                .param("customerId", customerId).param("eventId", eventId).update();
    }

    /** Which of these events the customer has favourited. */
    public Set<UUID> favoritesAmong(UUID customerId, Collection<UUID> eventIds) {
        if (eventIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql(
                "SELECT event_id FROM event_favorite WHERE customer_id = :customerId AND event_id IN (:eventIds)")
                .param("customerId", customerId).param("eventIds", eventIds).query(UUID.class).list());
    }

    /** The event's favourites whose notice was not sent yet. */
    public List<EventFavorite> findUnsent(UUID eventId) {
        return jdbc.sql("SELECT * FROM event_favorite WHERE event_id = :eventId AND notified_at IS NULL FOR UPDATE")
                .param("eventId", eventId).query(EventFavoriteRepository::row).list();
    }

    /** Also ends a running claim: it was for the old time. */
    public void reschedule(UUID favoriteId, Instant notifyAt, long eventVersion) {
        jdbc.sql("""
                UPDATE event_favorite SET notify_at = :notifyAt, scheduled_event_version = :version,
                       claimed_until = NULL
                 WHERE favorite_id = :id
                """)
                .param("notifyAt", utc(notifyAt)).param("version", eventVersion).param("id", favoriteId).update();
    }

    /**
     * Due favourites that nobody has claimed, locked until the transaction ends. {@code SKIP LOCKED}: rows that another
     * copy of the backend is claiming right now are passed over. Cancelled and ended events need no reminder.
     *
     * <p>Never-claimed ones come first, then the ones claimed longest ago, so favourites that can't be sent (Premium
     * has ended) don't hold up the others.
     */
    public List<DueFavorite> findDue(Instant now, int limit) {
        return jdbc.sql("""
                SELECT f.favorite_id, f.customer_id, f.scheduled_event_version, e.*
                  FROM event_favorite f JOIN regional_event e ON e.event_id = f.event_id
                 WHERE f.notified_at IS NULL AND f.notify_at <= :now
                   AND (f.claimed_until IS NULL OR f.claimed_until <= :now)
                   AND e.status = 'PUBLISHED' AND e.ends_at > :now
                 ORDER BY f.claimed_until NULLS FIRST, f.notify_at, f.favorite_id LIMIT :limit
                   FOR UPDATE OF f SKIP LOCKED
                """)
                .param("now", utc(now)).param("limit", limit)
                .query((rs, n) -> new DueFavorite(
                        rs.getObject("favorite_id", UUID.class),
                        rs.getObject("customer_id", UUID.class),
                        rs.getObject("event_id", UUID.class),
                        rs.getString("city_id"),
                        instant(rs, "starts_at"),
                        instant(rs, "ends_at"),
                        EventStatus.valueOf(rs.getString("status")),
                        rs.getLong("version"),
                        rs.getLong("scheduled_event_version")))
                .list();
    }

    public void claim(Collection<UUID> favoriteIds, Instant until) {
        if (favoriteIds.isEmpty()) {
            return;
        }
        jdbc.sql("UPDATE event_favorite SET claimed_until = :until WHERE favorite_id IN (:ids)")
                .param("until", utc(until)).param("ids", favoriteIds).update();
    }

    /** Does nothing without a claim: an admin edit during the sending ended it, and the new time needs its own notice. */
    public void markNotified(UUID favoriteId, Instant notifiedAt) {
        jdbc.sql("""
                UPDATE event_favorite SET notified_at = :at
                 WHERE favorite_id = :id AND notified_at IS NULL AND claimed_until IS NOT NULL
                """)
                .param("at", utc(notifiedAt)).param("id", favoriteId).update();
    }

    private static EventFavorite row(ResultSet rs, int rowNumber) throws SQLException {
        return new EventFavorite(
                rs.getObject("favorite_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("event_id", UUID.class),
                instant(rs, "created_at"),
                instant(rs, "notify_at"),
                rs.getLong("scheduled_event_version"));
    }
}
