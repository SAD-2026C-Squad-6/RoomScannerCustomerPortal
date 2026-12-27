package com.roomscanner.cp.eventnotification.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationActivationRepository {
    private final JdbcTemplate db;

    public NotificationActivationRepository(JdbcTemplate db) {
        this.db = db;
    }

    public void enqueue(UUID id) {
        db.update("""
                INSERT INTO core_outbox(aggregate_type, aggregate_key, aggregate_version, event_type, payload)
                VALUES ('ACTIVATION_TOKEN', ?, 1, 'ACCOUNT_ACTIVATION', '{}'::jsonb)
                """, id.toString());
    }

    public record Job(UUID messageId, UUID activationId, int attempt) {}

    /** One autocommitted claim. A crashed worker loses its lease after two minutes. */
    public Optional<Job> claim() {
        return db.query("""
                WITH due AS (
                    SELECT message_id FROM core_outbox
                    WHERE aggregate_type='ACTIVATION_TOKEN' AND event_type='ACCOUNT_ACTIVATION'
                      AND delivered_at IS NULL AND available_at <= now()
                    ORDER BY available_at, message_id LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                UPDATE core_outbox o SET attempt_count=attempt_count+1, available_at=now()+interval '2 minutes'
                FROM due WHERE o.message_id=due.message_id
                RETURNING o.message_id, o.aggregate_key::uuid, o.attempt_count
                """, (rs, i) -> new Job(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getInt(3)))
                .stream().findFirst();
    }

    /** Only the current claimant can close the job and report its terminal outcome. */
    public boolean finish(Job job, String result) {
        return db.update("""
                UPDATE core_outbox SET delivered_at=now(), last_error=?
                WHERE message_id=? AND attempt_count=? AND delivered_at IS NULL
                """, result, job.messageId(), job.attempt()) == 1;
    }

    public void retry(Job job, int delaySeconds) {
        db.update("""
                UPDATE core_outbox SET last_error='DELIVERY_UNCONFIRMED', available_at=now()+?*interval '1 second'
                WHERE message_id=? AND attempt_count=? AND delivered_at IS NULL
                """, delaySeconds, job.messageId(), job.attempt());
    }
}
