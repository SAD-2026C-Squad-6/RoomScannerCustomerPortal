package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.BookingOutcomes;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.JsonNodeFeature;

/**
 * What PP sends us by itself, saved once in {@code inbox_message}, so a repeat changes nothing (#37 §7). A message we
 * used is saved under {@code outcome:} and its {@code outcomeId}; one that is set aside for a person under
 * {@code set-aside:} and its envelope's {@code messageId}, so the same id can still arrive with correct data. Each kind
 * has its own prefix because PP chooses both ids: without it the correct message could look like a repeat. The booking
 * module may put a payout that came too early back to {@code RECEIVED} until its booking is known.
 */
@Repository
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class PartnerInbox {

    enum Receipt { NEW, REPEAT, OTHER_DATA }

    private final JdbcClient jdbc;
    /** Sorted, so the same data in another order is still the same data. */
    private final ObjectWriter sorted;

    PartnerInbox(JdbcClient jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.sorted = json.writer().with(JsonNodeFeature.WRITE_PROPERTIES_SORTED);
    }

    /**
     * Records the message in the transaction of what it changes: both are saved, or neither.
     *
     * @param outcomeId what makes this message one of a kind
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Receipt record(String outcomeId, JsonNode data) {
        String id = BookingOutcomes.inboxId(outcomeId);
        String text = sorted.writeValueAsString(data);
        byte[] hash = sha256(text);
        if (jdbc.sql("""
                INSERT INTO inbox_message (source_system, source_event_id, payload_hash, payload, status, processed_at)
                VALUES ('PP', :id, :hash, :payload::jsonb, 'PROCESSED', now()) ON CONFLICT DO NOTHING""")
                .param("id", id).param("hash", hash).param("payload", text).update() == 1) {
            return Receipt.NEW;
        }
        return jdbc.sql("SELECT payload_hash = :hash FROM inbox_message WHERE source_system = 'PP' "
                        + "AND source_event_id = :id")
                .param("hash", hash).param("id", id).query(Boolean.class).single() ? Receipt.REPEAT : Receipt.OTHER_DATA;
    }

    /**
     * Keeps a message we can't use, for a person to look at. The same message again is kept once. One with a zero
     * character is kept as {@code {"text": "…"}}: inside that text the character is written out, so it can be saved.
     */
    @Transactional
    public void setAside(PartnerMessage message, String reason) {
        String text = sorted.writeValueAsString(message.data());
        setAside(message.messageId(), text, fieldWithZero(message.data()) == null ? text : asText(text), reason);
    }

    /**
     * The same for a message with a field that is there twice. JSON data has room for one of the values only, so the whole
     * message is kept as it came, also as {@code {"text": "…"}}.
     */
    @Transactional
    public void setAsideAsItCame(String messageId, String text, String reason) {
        setAside(messageId, text, asText(text), reason);
    }

    private String asText(String text) {
        return sorted.writeValueAsString(Map.of("text", text));
    }

    private void setAside(String messageId, String text, String payload, String reason) {
        jdbc.sql("""
                INSERT INTO inbox_message (source_system, source_event_id, payload_hash, payload, status, last_error)
                VALUES ('PP', :id, :hash, :payload::jsonb, 'QUARANTINED', :reason) ON CONFLICT DO NOTHING""")
                .param("id", "set-aside:" + messageId).param("hash", sha256(text)).param("payload", payload)
                .param("reason", reason).update();
    }

    /**
     * The first field with a zero character (U+0000) in its name or its value, or null when there is none. JSON allows
     * that character, but PostgreSQL can't save it, not as text and not in {@code jsonb}.
     */
    static String fieldWithZero(JsonNode data) {
        return fieldWithZero("", data);
    }

    private static String fieldWithZero(String path, JsonNode value) {
        if (value.isString()) {
            return hasZero(value.asString()) ? path : null;
        }
        if (value.isArray()) {
            return value.valueStream().map(item -> fieldWithZero(path, item)).filter(Objects::nonNull).findFirst()
                    .orElse(null);
        }
        return value.propertyStream().map(field -> {
            String name = path.isEmpty() ? field.getKey() : path + "." + field.getKey();
            return hasZero(name) ? name.replace("\0", "\\u0000") : fieldWithZero(name, field.getValue());
        }).filter(Objects::nonNull).findFirst().orElse(null);
    }

    static boolean hasZero(String text) {
        return text.indexOf(0) >= 0;
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has it
        }
    }
}
