package com.roomscanner.cp.review.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("reviews")
public class ReviewIndex {
    private final JdbcTemplate core;
    public ReviewIndex(JdbcTemplate core) { this.core = core; }

    public record Position(UUID id, UUID provider, int shard, Instant createdAt) {}

    public Optional<Position> owned(UUID owner, UUID id) {
        return core.query("""
                SELECT review_id,provider_id,shard_no,created_at FROM review_locator
                WHERE customer_id=? AND review_id=? AND record_state='ACTIVE'
                """, (rs, n) -> new Position(id, UUID.fromString(rs.getString(2)), rs.getInt(3), rs.getTimestamp(4).toInstant()),
                owner, id).stream().findFirst();
    }

    public List<Position> page(UUID owner, Instant time, UUID before, int limit) {
        return core.query("""
                SELECT review_id,provider_id,shard_no,created_at FROM review_locator
                WHERE customer_id=? AND record_state='ACTIVE'
                  AND (?::uuid IS NULL OR (created_at,review_id) < (?,?))
                ORDER BY created_at DESC,review_id DESC LIMIT ?
                """, (rs, n) -> new Position(rs.getObject(1, UUID.class), UUID.fromString(rs.getString(2)),
                rs.getInt(3), rs.getTimestamp(4).toInstant()), owner, before,
                time == null ? null : Timestamp.from(time), before, limit);
    }

    public record Event(UUID id, UUID customer, UUID provider, String booking, long version, String state,
                        Instant createdAt) {}

    public void apply(int shard, Event event) {
        core.update("""
                INSERT INTO review_locator(review_id,provider_id,shard_no,customer_id,booking_ref,
                                           record_state,record_version,created_at)
                VALUES(?,?,?,?,?,?,?,?)
                ON CONFLICT (review_id) DO UPDATE SET record_state=excluded.record_state,
                    record_version=excluded.record_version,updated_at=now()
                WHERE review_locator.record_version < excluded.record_version
                """, event.id(), event.provider().toString(), shard, event.customer(), event.booking(),
                event.state(), event.version(), Timestamp.from(event.createdAt()));
    }
}
