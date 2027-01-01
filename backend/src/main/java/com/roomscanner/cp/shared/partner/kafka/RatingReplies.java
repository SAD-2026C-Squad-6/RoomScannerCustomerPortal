package com.roomscanner.cp.shared.partner.kafka;

import jakarta.annotation.PostConstruct;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;

/** K3: persist the first exact wire reply (including errors) before attempting to publish it. */
@Repository
@DependsOnDatabaseInitialization
@Profile("reviews")
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class RatingReplies {
    private static final Set<String> NULL_AS_ABSENT = Set.of(
            "providerId", "providerIds", "scope", "commentsCursor", "commentsLimit");
    private final JdbcTemplate db;

    RatingReplies(JdbcTemplate db) { this.db = db; }

    @PostConstruct
    void requireSharedInbox() {
        // Fail at startup if #150's core migration has not landed. Never consume and discard requests.
        db.execute("SELECT source_event_id, payload_hash, payload FROM inbox_message WHERE false");
    }

    private record Saved(byte[] hash, String reply) {}

    Optional<String> first(PartnerMessage request, String key, Supplier<String> calculate) {
        String id = "rating:" + request.messageId();
        byte[] hash = fingerprint(request, key, canonical(request.data()));
        // A saved answer decides alone: it knows its own IDs and key, and one from before #127 has no row for them.
        var saved = find(id);
        if (saved.isPresent()) return replay(saved.get(), hash);
        return hasItsFirstIds(request, key) ? first(id, hash, calculate) : Optional.empty();
    }

    /**
     * The same for a request with a field twice, under a name of its own: a resend gets the saved refusal, and the
     * corrected request may still use its IDs. Empty when this ID was refused before for another field, or came with
     * another correlation ID or key.
     */
    Optional<String> firstRefusal(FieldTwiceException twice, String key, Supplier<String> refusal) {
        PartnerMessage request = twice.envelope();
        if (!hasItsFirstIds(request, key)) return Optional.empty();
        return first("rating-twice:" + request.messageId(), fingerprint(request, key, twice.field()), refusal);
    }

    /**
     * A message ID belongs to the correlation ID and key it first came with, refused or answered. They have a row of
     * their own, because the two replies above can't see each other, and another key can reach another CP replica.
     */
    private boolean hasItsFirstIds(PartnerMessage request, String key) {
        return first("rating-ids:" + request.messageId(), fingerprint(request, key, ""), () -> "").isPresent();
    }

    // Each SQL statement commits independently. The unique inbox key elects the winner even across CP replicas.
    private Optional<String> first(String id, byte[] hash, Supplier<String> calculate) {
        var saved = find(id);
        if (saved.isEmpty()) {
            String reply = calculate.get();
            int inserted = db.update("""
                    INSERT INTO inbox_message(source_system,source_event_id,payload_hash,payload,status,processed_at)
                    VALUES ('PP',?,?,jsonb_build_object('reply',?::text),'PROCESSED',now())
                    ON CONFLICT (source_system,source_event_id) DO NOTHING
                    """, id, hash, reply);
            if (inserted == 1) return Optional.of(reply);
            saved = find(id);
        }
        return replay(saved.orElseThrow(), hash);
    }

    private static Optional<String> replay(Saved row, byte[] hash) {
        if (row.reply() == null) throw new IllegalStateException("Missing saved rating reply");
        return Arrays.equals(row.hash(), hash) ? Optional.of(row.reply()) : Optional.empty();
    }

    private Optional<Saved> find(String id) {
        return db.query("""
                SELECT payload_hash,payload->>'reply' FROM inbox_message
                WHERE source_system='PP' AND source_event_id=?
                """, (rs, i) -> new Saved(rs.getBytes(1), rs.getString(2)), id).stream().findFirst();
    }

    private byte[] fingerprint(PartnerMessage request, String key, String content) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (var part : new String[] {request.operation(), request.correlationId(), key}) {
                byte[] bytes = part == null ? null : part.getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(4).putInt(bytes == null ? -1 : bytes.length).array());
                if (bytes != null) digest.update(bytes);
            }
            return digest.digest(content.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    // Field order can change between resends. The order of the provider array is significant.
    private String canonical(JsonNode data) {
        if (!data.isObject()) return data.toString();
        var sorted = tools.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        // A retry from a serializer that omits unused fields must still find the first reply.
        data.propertyNames().stream().sorted()
                .filter(name -> !NULL_AS_ABSENT.contains(name) || data.hasNonNull(name))
                .forEach(name -> sorted.set(name, data.get(name)));
        return sorted.toString();
    }
}
