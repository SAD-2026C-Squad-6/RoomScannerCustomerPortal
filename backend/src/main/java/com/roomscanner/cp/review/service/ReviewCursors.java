package com.roomscanner.cp.review.service;

import static com.roomscanner.cp.review.api.ReviewReadErrorCode.*;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.roomscanner.cp.review.api.ReviewReadException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Encrypt the continuation as well as authenticating it. No internal version is visible on the wire. */
@Component
@Profile("reviews")
class ReviewCursors {
    private static final JWEHeader HEADER = new JWEHeader(JWEAlgorithm.DIR, EncryptionMethod.A256GCM);
    private final ObjectMapper json;
    private final Clock clock;
    private final byte[] key;

    ReviewCursors(@Value("${CP_REVIEW_CURSOR_KEY}") String secret, Clock clock, ObjectMapper json) {
        this.key = Base64.getDecoder().decode(secret);
        if (key.length != 32) throw new IllegalArgumentException("Use a separate 32-byte review cursor key");
        this.clock = clock;
        this.json = json;
    }

    record Position(int format, String query, long version, Instant time, UUID id, Instant expires) {}

    String issue(String query, long version, Instant time, UUID id) {
        try {
            var position = new Position(1, query, version, time, id, clock.instant().plusSeconds(900));
            var object = new JWEObject(HEADER, new Payload(json.writeValueAsString(position)));
            object.encrypt(new DirectEncrypter(key));
            return object.serialize();
        } catch (JOSEException failure) {
            throw new ReviewReadException(REVIEW_READ_UNAVAILABLE);
        }
    }

    Position read(String value, String query) {
        if (value == null) return null;
        if (value.length() > 1024) throw new ReviewReadException(INVALID_CURSOR);
        try {
            var object = JWEObject.parse(value);
            if (!object.getHeader().toJSONObject().equals(HEADER.toJSONObject())) throw new ReviewReadException(INVALID_CURSOR);
            object.decrypt(new DirectDecrypter(key));
            Position p = json.readValue(object.getPayload().toString(), Position.class);
            if (p.format() == 1 && query.equals(p.query()) && clock.instant().isBefore(p.expires())) return p;
        } catch (Exception ignored) {
            // Collapse malformed inputs and authentication failures into the same public error.
        }
        throw new ReviewReadException(INVALID_CURSOR);
    }
}
