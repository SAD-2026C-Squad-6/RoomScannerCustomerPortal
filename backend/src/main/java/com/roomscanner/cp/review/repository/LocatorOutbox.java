package com.roomscanner.cp.review.repository;

import com.roomscanner.cp.review.repository.ReviewIndex.Event;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
@Profile("reviews")
public class LocatorOutbox {
    private final ShardDirectory shards;
    private final ReviewIndex index;
    private final ObjectMapper json;

    public LocatorOutbox(ShardDirectory shards, ReviewIndex index, ObjectMapper json) {
        this.shards = shards;
        this.index = index;
        this.json = json;
    }

    public void enqueue(JdbcTemplate db, Event event) {
        db.update("""
                INSERT INTO review_outbox(aggregate_type,aggregate_key,aggregate_version,event_type,payload)
                VALUES ('REVIEW',?,?,?,?::jsonb)
                """, event.id().toString(), event.version(), "REVIEW_" + event.state(), json.writeValueAsString(event));
    }

    // A crash after the core write causes a replay. The core only accepts strictly newer versions.
    @Scheduled(fixedDelayString = "${cp.review.relay-delay-ms:15000}")
    public void relay() {
        for (int shard : shards.writableShards()) flush(shard, null);
    }

    public void flush(int shard, UUID changed) {
        try {
            shards.write(shard, db -> {
                var rows = db.queryForList("""
                        SELECT message_id,payload::text AS body FROM review_outbox
                        WHERE delivered_at IS NULL AND available_at<=now()
                          AND (?::text IS NULL OR aggregate_key=?)
                        ORDER BY created_at LIMIT 32 FOR UPDATE SKIP LOCKED
                        """, changed == null ? null : changed.toString(), changed == null ? null : changed.toString());
                for (var row : rows) {
                    UUID id = (UUID) row.get("message_id");
                    try {
                        index.apply(shard, json.readValue((String) row.get("body"), Event.class));
                    } catch (RuntimeException ex) {
                        db.update("""
                                UPDATE review_outbox SET attempt_count=attempt_count+1,
                                available_at=now()+interval '30 seconds',last_error='INDEX_WRITE_FAILED'
                                WHERE message_id=?
                                """, id);
                        continue;
                    }
                    db.update("UPDATE review_outbox SET delivered_at=now(),last_error=NULL WHERE message_id=?", id);
                }
                return null;
            });
        } catch (RuntimeException ex) {
            LoggerFactory.getLogger(LocatorOutbox.class).warn("Review index sync deferred for shard {}", shard);
        }
    }
}
