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
 * or a restart (#37 §7). There are two kinds. A question (search, rooms, cities, quote, may review) that stays
 * unanswered is sent again 3 times and then dropped. A booking, a cancellation or an event.favorited is kept: it is sent
 * again for about an hour, and a late answer still counts.
 */
@Repository
class SavedRequests {

    /** The operations that must not get lost (External contract, "Resend and repeats"). */
    private static final List<String> KEPT =
            List.of(BookingMessages.CREATE, BookingMessages.CANCEL, EventMessages.FAVORITED);

    /**
     * The key a saved request goes out under: its aggregate_key, except for event.favorited. That one keeps the favourite
     * and the event version in aggregate_key, for the answer, and is sent under its eventId (contract 5c).
     */
    private static final String SEND_KEY = "CASE WHEN operation = '" + EventMessages.FAVORITED
            + "' THEN payload #>> '{data,eventId}' ELSE aggregate_key END";

    /** The first send and the 3 resends. */
    private static final int MAX_SENDS = 4;
    /**
     * The same 4, then one a minute: about an hour of running. It counts sends and not the clock, so a backend that was
     * off for a while doesn't give up on a paid booking when it starts again.
     */
    private static final int MAX_SENDS_KEPT = 64;

    /** @param message the exact text to send; the key decides its place in the topic */
    record SavedRequest(UUID requestId, String operation, String key, String message) {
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
    public SavedRequest save(UUID requestId, String operation, String aggregateType, String key, String message) {
        // First resend: the 5 s wait, then 1 s.
        return jdbc.sql("""
                INSERT INTO kafka_request (request_id, topic, reply_topic, operation, aggregate_type, aggregate_key,
                                           payload, attempt_count, last_sent_at, next_retry_at)
                VALUES (:id, :topic, :replyTopic, :operation, :type, :key, :message::jsonb, 1, now(),
                        now() + interval '6 seconds')
                RETURNING request_id, operation, aggregate_key AS key, payload::text AS message""")
                .param("id", requestId)
                .param("topic", PartnerTopics.PP_REQUESTS)
                .param("replyTopic", PartnerTopics.PP_RESPONSES)
                .param("operation", operation)
                .param("type", aggregateType)
                .param("key", key)
                .param("message", message)
                .query(SavedRequest.class).single();
    }

    /**
     * Saves a request that must not get lost and is sent right away by its caller, which waits for the broker. Counted as
     * sent; if the broker doesn't take it, call {@link #forget}, so nothing goes out that the caller reported as failed.
     *
     * @param key the aggregate_key; the message goes out under {@code sendKey}
     */
    @Transactional(propagation = Propagation.NEVER)
    public SavedRequest saveKeptForSending(UUID requestId, String operation, String aggregateType, String key,
            String message) {
        return jdbc.sql("""
                INSERT INTO kafka_request (request_id, topic, reply_topic, operation, aggregate_type, aggregate_key,
                                           payload, attempt_count, last_sent_at, next_retry_at)
                VALUES (:id, :topic, :replyTopic, :operation, :type, :key, :message::jsonb, 1, now(),
                        now() + interval '6 seconds')
                RETURNING request_id, operation, %s AS key, payload::text AS message""".formatted(SEND_KEY))
                .param("id", requestId)
                .param("topic", PartnerTopics.PP_REQUESTS)
                .param("replyTopic", PartnerTopics.CP_EVENTS)
                .param("operation", operation)
                .param("type", aggregateType)
                .param("key", key)
                .param("message", message)
                .query(SavedRequest.class).single();
    }

    /** Deletes a request whose first send the broker didn't take, so it is never sent. */
    public void forget(UUID requestId) {
        jdbc.sql("DELETE FROM kafka_request WHERE request_id = ? AND status = 'PENDING'").params(requestId).update();
    }

    /**
     * Saves a request that must not get lost, in the transaction of the change it belongs to. It is due at once, so
     * {@link PartnerResends} sends it right after the commit, or after a restart.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveKept(UUID requestId, String operation, String aggregateType, String key, String message) {
        jdbc.sql("""
                INSERT INTO kafka_request (request_id, topic, reply_topic, operation, aggregate_type, aggregate_key,
                                           payload, next_retry_at)
                VALUES (:id, :topic, :replyTopic, :operation, :type, :key, :message::jsonb, now())""")
                .param("id", requestId)
                .param("topic", PartnerTopics.PP_REQUESTS)
                .param("replyTopic", PartnerTopics.PP_RESPONSES)
                .param("operation", operation)
                .param("type", aggregateType)
                .param("key", key)
                .param("message", message).update();
    }

    /** False when nothing was open under this ID: a repeated, late or unknown reply. */
    public boolean markReplied(UUID requestId, String operation) {
        return jdbc.sql("""
                UPDATE kafka_request SET status = 'REPLIED', replied_at = now(), next_retry_at = NULL
                WHERE request_id = ? AND operation = ? AND status = 'PENDING'""")
                .params(requestId, operation).update() == 1;
    }

    /**
     * Closes a kept request with PP's answer and returns its key. Also when it was answered or given up before: the
     * caller decides whether this answer still changes something. Empty when it isn't one of ours.
     */
    public Optional<String> answerKept(UUID requestId, String operation) {
        return jdbc.sql("""
                UPDATE kafka_request SET status = 'REPLIED', replied_at = COALESCE(replied_at, now()),
                                         next_retry_at = NULL, last_error = NULL
                WHERE request_id = ? AND operation = ?
                RETURNING aggregate_key""")
                .params(requestId, operation).query(String.class).optional();
    }

    /**
     * Like {@link #answerKept}, but empty for a repeated answer too. An answer after we gave up, or after
     * {@link #markUnusable}, is still the first.
     */
    public Optional<String> firstAnswerKept(UUID requestId, String operation) {
        return jdbc.sql("""
                UPDATE kafka_request SET status = 'REPLIED', replied_at = now(), next_retry_at = NULL, last_error = NULL
                WHERE request_id = ? AND operation = ? AND status <> 'REPLIED'
                RETURNING aggregate_key""")
                .params(requestId, operation).query(String.class).optional();
    }

    /** The answer was no use: we don't ask again, because PP would repeat it, but {@link #firstAnswerKept} still takes one. */
    public void markUnusable(UUID requestId) {
        jdbc.sql("""
                UPDATE kafka_request SET status = 'FAILED', replied_at = NULL, last_error = 'Answer not usable'
                WHERE request_id = ?""").param(requestId).update();
    }

    /**
     * Takes one request that is due, for 30 s: nobody else sends it meanwhile, and if we stop before {@link #sent} or
     * {@link #notSent}, it is due again. Taking it is not a send yet, so it costs no try.
     */
    public Optional<SavedRequest> takeDue() {
        return jdbc.sql("""
                UPDATE kafka_request SET next_retry_at = now() + interval '30 seconds'
                WHERE request_id = (SELECT request_id FROM kafka_request
                                    WHERE status = 'PENDING' AND next_retry_at <= now()
                                      AND attempt_count < CASE WHEN operation IN (:kept) THEN :maxKept ELSE :max END
                                    ORDER BY next_retry_at LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING request_id, operation, %s AS key, payload::text AS message""".formatted(SEND_KEY))
                .param("kept", KEPT).param("maxKept", MAX_SENDS_KEPT).param("max", MAX_SENDS)
                .query(SavedRequest.class).optional();
    }

    /**
     * Kafka has the message: counts the try and plans the next one. 6 s after the first send (the 5 s wait, then 1 s),
     * 3 s, 9 s, then the 5 s wait for a question's last send, or a minute between the sends of a kept one. Changes
     * nothing when PP's answer was faster.
     */
    public void sent(UUID requestId) {
        jdbc.sql("""
                UPDATE kafka_request
                SET attempt_count = attempt_count + 1, last_sent_at = now(), last_error = NULL,
                    next_retry_at = now() + CASE WHEN attempt_count = 0 THEN interval '6 seconds'
                                                 WHEN attempt_count = 1 THEN interval '3 seconds'
                                                 WHEN attempt_count = 2 THEN interval '9 seconds'
                                                 WHEN operation IN (:kept) THEN interval '1 minute'
                                                 ELSE interval '5 seconds' END
                WHERE request_id = :id AND status = 'PENDING'""")
                .param("kept", KEPT).param("id", requestId).update();
    }

    /**
     * Kafka didn't take the message: it is due again in 5 s. A kept request loses no try, so a long outage can't use them
     * up. A question does: after a while nobody needs its answer any more.
     */
    public void notSent(UUID requestId) {
        jdbc.sql("""
                UPDATE kafka_request
                SET attempt_count = attempt_count + CASE WHEN operation IN (:kept) THEN 0 ELSE 1 END,
                    next_retry_at = now() + interval '5 seconds', last_error = 'Kafka is not reachable'
                WHERE request_id = :id AND status = 'PENDING'""")
                .param("kept", KEPT).param("id", requestId).update();
    }

    /** Drops the questions whose last resend got no answer either, and returns their IDs. */
    public List<UUID> giveUp() {
        return jdbc.sql("""
                UPDATE kafka_request SET status = 'FAILED', next_retry_at = NULL, last_error = 'No reply'
                WHERE status = 'PENDING' AND next_retry_at <= now() AND attempt_count >= :max
                  AND operation NOT IN (:kept)
                RETURNING request_id""")
                .param("max", MAX_SENDS).param("kept", KEPT).query(UUID.class).list();
    }

    /** Deletes questions that were answered or dropped a week ago: every search leaves a row. Kept ones stay. */
    public int deleteOldQuestions() {
        return jdbc.sql("""
                DELETE FROM kafka_request
                WHERE status <> 'PENDING' AND operation NOT IN (:kept) AND last_sent_at < now() - interval '7 days'""")
                .param("kept", KEPT).update();
    }

    /**
     * Stops sending one kept request of these operations whose last send got no answer either. The key in the result is
     * its aggregate_key.
     */
    public Optional<SavedRequest> giveUpKept(String... operations) {
        return jdbc.sql("""
                UPDATE kafka_request SET status = 'FAILED', next_retry_at = NULL, last_error = 'No reply'
                WHERE request_id = (SELECT request_id FROM kafka_request
                                    WHERE status = 'PENDING' AND next_retry_at <= now() AND attempt_count >= :max
                                      AND operation IN (:operations)
                                    ORDER BY next_retry_at LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING request_id, operation, aggregate_key AS key, payload::text AS message""")
                .param("max", MAX_SENDS_KEPT).param("operations", List.of(operations)).query(SavedRequest.class).optional();
    }
}
