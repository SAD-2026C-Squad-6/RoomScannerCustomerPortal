package com.roomscanner.cp.shared.partner.kafka;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every request to PP, in {@code kafka_request}: saved before it is sent, so it can be sent again after a lost message
 * or a restart (#37 §7). All of them are questions so far (search, rooms, cities, quote): one that stays unanswered is
 * sent again 3 times and then dropped.
 */
@Repository
class SavedRequests {

    /** The first send and the 3 resends. */
    private static final int MAX_SENDS = 4;

    /** @param message the exact text to send; the key decides its place in the topic */
    record SavedRequest(UUID requestId, String key, String message) {
    }

    private final JdbcClient jdbc;

    SavedRequests(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Saves a request that is about to be sent for the first time. PostgreSQL's {@code jsonb} rewrites the spaces and
     * the order of the fields, so send the returned text: every resend is then the same, letter for letter.
     *
     * <p>Not allowed inside a transaction: the caller would hold a database connection while it waits for PP.
     */
    @Transactional(propagation = Propagation.NEVER)
    public SavedRequest save(UUID requestId, String operation, String aggregateType, String message) {
        // First resend: the 5 s wait, then 1 s.
        return jdbc.sql("""
                INSERT INTO kafka_request (request_id, topic, reply_topic, operation, aggregate_type, aggregate_key,
                                           payload, attempt_count, last_sent_at, next_retry_at)
                VALUES (:id, :topic, :replyTopic, :operation, :type, :key, :message::jsonb, 1, now(),
                        now() + interval '6 seconds')
                RETURNING request_id, aggregate_key AS key, payload::text AS message""")
                .param("id", requestId)
                .param("topic", PartnerTopics.PP_REQUESTS)
                .param("replyTopic", PartnerTopics.PP_RESPONSES)
                .param("operation", operation)
                .param("type", aggregateType)
                .param("key", requestId.toString())
                .param("message", message)
                .query(SavedRequest.class).single();
    }

    /** False when nothing was open under this ID: a repeated, late or unknown reply. */
    public boolean markReplied(UUID requestId, String operation) {
        return jdbc.sql("""
                UPDATE kafka_request SET status = 'REPLIED', replied_at = now(), next_retry_at = NULL
                WHERE request_id = ? AND operation = ? AND status = 'PENDING'""")
                .params(requestId, operation).update() == 1;
    }

    /**
     * Takes one request whose resend is due and plans the next step: 3 s, 9 s, then the 5 s wait for the last one. A
     * row another backend is taking right now is skipped, so it is never sent twice at once.
     */
    public Optional<SavedRequest> takeDue() {
        return jdbc.sql("""
                UPDATE kafka_request
                SET attempt_count = attempt_count + 1, last_sent_at = now(),
                    next_retry_at = now() + CASE attempt_count WHEN 1 THEN interval '3 seconds'
                                                               WHEN 2 THEN interval '9 seconds'
                                                               ELSE interval '5 seconds' END
                WHERE request_id = (SELECT request_id FROM kafka_request
                                    WHERE status = 'PENDING' AND next_retry_at <= now() AND attempt_count < ?
                                    ORDER BY next_retry_at LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING request_id, aggregate_key AS key, payload::text AS message""")
                .param(MAX_SENDS).query(SavedRequest.class).optional();
    }

    /** Closes the requests whose last resend got no answer either, and returns their IDs. */
    public List<UUID> giveUp() {
        return jdbc.sql("""
                UPDATE kafka_request SET status = 'FAILED', next_retry_at = NULL, last_error = 'No reply'
                WHERE status = 'PENDING' AND next_retry_at <= now() AND attempt_count >= ?
                RETURNING request_id""")
                .param(MAX_SENDS).query(UUID.class).list();
    }
}
