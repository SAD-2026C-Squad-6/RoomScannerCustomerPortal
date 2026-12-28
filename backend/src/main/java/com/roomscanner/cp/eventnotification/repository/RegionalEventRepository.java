package com.roomscanner.cp.eventnotification.repository;

import static com.roomscanner.cp.eventnotification.repository.EventSql.instant;
import static com.roomscanner.cp.eventnotification.repository.EventSql.utc;

import com.roomscanner.cp.eventnotification.api.EventStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Data access for {@code regional_event}. Only the Events service uses it. */
@Repository
public class RegionalEventRepository {

    private final JdbcClient jdbc;

    public RegionalEventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Where the previous page stopped: the start time and ID of its last event. */
    public record After(Instant startsAt, UUID eventId) {
    }

    public RegionalEvent insert(UUID adminAccountId, String cityId, String name, String description, String location,
            Instant startsAt, Instant endsAt) {
        return jdbc.sql("""
                INSERT INTO regional_event (created_by_account_id, city_id, name, description, location, starts_at, ends_at)
                VALUES (:admin, :cityId, :name, :description, :location, :startsAt, :endsAt) RETURNING *
                """)
                .param("admin", adminAccountId).param("cityId", cityId).param("name", name)
                .param("description", description).param("location", location)
                .param("startsAt", utc(startsAt)).param("endsAt", utc(endsAt))
                .query(RegionalEventRepository::row).single();
    }

    public Optional<RegionalEvent> find(UUID eventId) {
        return jdbc.sql("SELECT * FROM regional_event WHERE event_id = :id")
                .param("id", eventId).query(RegionalEventRepository::row).optional();
    }

    /** Keeps the event from being edited until the transaction ends; several customers may favourite it at once. */
    public Optional<RegionalEvent> findForShare(UUID eventId) {
        return jdbc.sql("SELECT * FROM regional_event WHERE event_id = :id FOR SHARE")
                .param("id", eventId).query(RegionalEventRepository::row).optional();
    }

    /** Saves the edited event if nobody else edited it first; empty when {@code event.version()} is out of date. */
    public Optional<RegionalEvent> update(RegionalEvent event) {
        return jdbc.sql("""
                UPDATE regional_event
                   SET city_id = :cityId, name = :name, description = :description, location = :location,
                       starts_at = :startsAt, ends_at = :endsAt, status = :status,
                       version = version + 1, updated_at = now()
                 WHERE event_id = :id AND version = :version RETURNING *
                """)
                .param("cityId", event.cityId()).param("name", event.name())
                .param("description", event.description()).param("location", event.location())
                .param("startsAt", utc(event.startsAt())).param("endsAt", utc(event.endsAt()))
                .param("status", event.status().name())
                .param("id", event.eventId()).param("version", event.version())
                .query(RegionalEventRepository::row).optional();
    }

    /** Published events that end after {@code from}, soonest first. {@code cityId} and {@code after} may be null. */
    public List<RegionalEvent> findPublished(String cityId, Instant from, After after, int limit) {
        String sql = "SELECT * FROM regional_event e WHERE e.status = 'PUBLISHED' AND e.ends_at > :from"
                + (cityId == null ? "" : " AND e.city_id = :cityId");
        var query = page(sql, after, limit).param("from", utc(from));
        return (cityId == null ? query : query.param("cityId", cityId)).query(RegionalEventRepository::row).list();
    }

    /** Every event that hasn't ended at {@code now}, published or cancelled, soonest first: the admin page (#134). */
    public List<RegionalEvent> findNotEnded(Instant now, After after, int limit) {
        return page("SELECT * FROM regional_event e WHERE e.ends_at > :now", after, limit).param("now", utc(now))
                .query(RegionalEventRepository::row).list();
    }

    /** The customer's favourite events in every city, soonest first, also cancelled ones (their status says so). */
    public List<RegionalEvent> findFavorites(UUID customerId, After after, int limit) {
        String sql = "SELECT e.* FROM regional_event e JOIN event_favorite f ON f.event_id = e.event_id"
                + " WHERE f.customer_id = :customerId";
        return page(sql, after, limit).param("customerId", customerId).query(RegionalEventRepository::row).list();
    }

    private JdbcClient.StatementSpec page(String sql, After after, int limit) {
        String order = " ORDER BY e.starts_at, e.event_id LIMIT :limit";
        if (after == null) {
            return jdbc.sql(sql + order).param("limit", limit);
        }
        return jdbc.sql(sql + " AND (e.starts_at, e.event_id) > (:afterStart, :afterId)" + order)
                .param("limit", limit).param("afterStart", utc(after.startsAt())).param("afterId", after.eventId());
    }

    private static RegionalEvent row(ResultSet rs, int rowNumber) throws SQLException {
        return new RegionalEvent(
                rs.getObject("event_id", UUID.class),
                rs.getString("city_id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getString("location"),
                instant(rs, "starts_at"),
                instant(rs, "ends_at"),
                EventStatus.valueOf(rs.getString("status")),
                rs.getLong("version"));
    }
}
