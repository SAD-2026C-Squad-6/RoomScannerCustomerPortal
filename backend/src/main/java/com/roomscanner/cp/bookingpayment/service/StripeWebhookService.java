package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.PaymentAttempt;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.net.Webhook;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Stripe's messages (contract 7i). We read our few fields ourselves: Stripe's Java classes come back empty when the
 * account uses another API version than the library.
 */
@Service
class StripeWebhookService implements StripeWebhookInternalApi {

    private static final Logger log = LoggerFactory.getLogger(StripeWebhookService.class);
    private static final String COMPLETED = "checkout.session.completed";
    private static final String EXPIRED = "checkout.session.expired";
    private static final String DECLINED = "payment_intent.payment_failed";
    private static final Set<String> OURS = Set.of(COMPLETED, EXPIRED, DECLINED);

    private final PaymentAttemptRepository attempts;
    private final PaymentResults results;
    private final TransactionTemplate transaction;
    private final ObjectMapper json;
    private final String secret;
    private final Clock clock;

    StripeWebhookService(PaymentAttemptRepository attempts, PaymentResults results,
            PlatformTransactionManager transactions, ObjectMapper json,
            @Value("${cp.stripe.webhook-secret:}") String secret, Clock clock) {
        this.attempts = attempts;
        this.results = results;
        this.transaction = new TransactionTemplate(transactions);
        this.json = json;
        this.secret = secret.strip();
        this.clock = clock;
    }

    @Override
    public void receive(byte[] body, String signature) {
        checkSignature(body, signature);
        JsonNode event = json.readTree(body);
        String type = event.path("type").asString("");
        if (!OURS.contains(type)) {
            return;
        }
        // The event id and everything it changes are saved together. An error rolls back both, we answer 500, and
        // Stripe sends the event again.
        try {
            transaction.executeWithoutResult(status -> apply(event, type, sha256(body)));
        } catch (RuntimeException e) {
            // Money may have been taken, so this must be visible in our log too.
            log.error("Stripe event {} ({}) was not saved: {}", event.path("id").asString(), type, e.toString());
            throw e;
        }
    }

    private void checkSignature(byte[] body, String signature) {
        if (secret.isEmpty()) {
            log.warn("A Stripe message was refused: STRIPE_WEBHOOK_SECRET is not set");
            throw badSignature();
        }
        if (signature == null) {
            throw badSignature();
        }
        try {
            // Also refuses a message signed more than 5 minutes ago, so an old one can't be replayed.
            Webhook.Signature.verifyHeader(new String(body, StandardCharsets.UTF_8), signature, secret,
                    Webhook.DEFAULT_TOLERANCE);
        } catch (SignatureVerificationException | NumberFormatException e) { // the second: "t=abc"
            throw badSignature();
        }
    }

    private void apply(JsonNode event, String type, byte[] hash) {
        JsonNode object = event.path("data").path("object");
        Optional<PaymentAttempt> found = find(object);
        if (found.isEmpty()) {
            // For example from "stripe trigger", or a teammate's payment on the same Stripe account.
            log.info("Stripe event {} is not about one of our payments", event.path("id").asString());
            return;
        }
        UUID paymentId = found.get().paymentId();
        if (!attempts.recordStripeEvent(event.path("id").asString(), hash, summary(event, type, object), clock.instant())) {
            return; // the same event again
        }
        switch (type) {
            case COMPLETED -> {
                if ("paid".equals(object.path("payment_status").asString(""))) {
                    results.paid(paymentId, object.path("payment_intent").asString(),
                            new Money(object.path("amount_total").asLong(),
                                    object.path("currency").asString().toUpperCase(Locale.ROOT)),
                            Instant.ofEpochSecond(event.path("created").asLong()));
                }
            }
            case EXPIRED -> results.failed(paymentId, PaymentResults.EXPIRED);
            case DECLINED -> {
                JsonNode error = object.path("last_payment_error");
                results.declined(paymentId, text(error, "code"), text(error, "decline_code"));
            }
            default -> throw new IllegalStateException("Unexpected type " + type);
        }
    }

    private Optional<PaymentAttempt> find(JsonNode object) {
        String id = text(object, "id");
        Optional<PaymentAttempt> bySession = id == null ? Optional.empty() : attempts.findBySession(id);
        return bySession.or(() -> {
            String key = text(object.path("metadata"), "idempotencyKey");
            try {
                return key == null ? Optional.empty() : attempts.findByKey(UUID.fromString(key));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        });
    }

    /** Only what we use: Stripe's full message also holds the customer's name and email. */
    private String summary(JsonNode event, String type, JsonNode object) {
        Map<String, Object> kept = new LinkedHashMap<>();
        kept.put("type", type);
        kept.put("created", event.path("created").asLong());
        kept.put("objectId", text(object, "id"));
        kept.put("paymentIntent", text(object, "payment_intent"));
        kept.put("paymentStatus", text(object, "payment_status"));
        return json.writeValueAsString(kept);
    }

    private static String text(JsonNode node, String field) {
        return node.path(field).isString() ? node.path(field).asString() : null;
    }

    private static byte[] sha256(byte[] body) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(body);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has it
        }
    }

    private static ApiException badSignature() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SIGNATURE", "The signature is missing or not valid.");
    }
}
