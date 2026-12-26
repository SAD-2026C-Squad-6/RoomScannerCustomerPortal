package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.repository.PaymentAttempt;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.PageState;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.Status;
import com.roomscanner.cp.shared.error.ApiException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.net.Webhook;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.LinkedHashMap;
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
    private final PaymentGateway gateway;
    private final PaymentResults results;
    private final TransactionTemplate transaction;
    private final ObjectMapper json;
    private final String secret;
    private final Clock clock;

    StripeWebhookService(PaymentAttemptRepository attempts, PaymentGateway gateway, PaymentResults results,
            PlatformTransactionManager transactions, ObjectMapper json,
            @Value("${cp.stripe.webhook-secret:}") String secret, Clock clock) {
        this.attempts = attempts;
        this.gateway = gateway;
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
        JsonNode object = event.path("data").path("object");
        String system = text(object.path("metadata"), PaymentService.SYSTEM_LABEL);
        if (system != null && !PaymentService.OUR_SYSTEM.equals(system)) {
            return; // Team 11's own payment, on the Stripe account we share
        }
        Optional<PaymentAttempt> found = find(object);
        if (found.isEmpty()) {
            // For example from "stripe trigger", or from a teammate's computer.
            log.info("Stripe event {} is not about one of our payments", event.path("id").asString());
            return;
        }
        // The event id and everything it changes are saved together. An error rolls back both, we answer 500, and
        // Stripe sends the event again.
        try {
            PageState paid = COMPLETED.equals(type) ? paidPage(found.get(), object) : null; // no transaction is open yet
            transaction.executeWithoutResult(status ->
                    apply(found.get().paymentId(), event, type, sha256(body), paid));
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

    /**
     * The paid page as Stripe has it now; {@code null} when there is nothing to record. The message only has the time it
     * was written. PP compares the time of the charge with the quote's deadline, so it is read the same way as
     * everywhere else: whoever sees the payment first, PP gets the same time.
     */
    private PageState paidPage(PaymentAttempt attempt, JsonNode session) {
        if (attempt.isSucceeded() || !"paid".equals(text(session, "payment_status"))) {
            return null;
        }
        PageState page = gateway.read(text(session, "id"));
        if (page.status() != Status.PAID) {
            throw new IllegalStateException("Payment " + attempt.paymentId() + ": Stripe's page is " + page.status());
        }
        return page;
    }

    private void apply(UUID paymentId, JsonNode event, String type, byte[] hash, PageState paid) {
        JsonNode object = event.path("data").path("object");
        if (!attempts.recordStripeEvent(event.path("id").asString(), hash, summary(event, type, object), clock.instant())) {
            return; // the same event again
        }
        switch (type) {
            case COMPLETED -> {
                if (paid != null) {
                    results.apply(paymentId, paid);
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
        return bySession.or(() -> byMetadata(object.path("metadata")));
    }

    /**
     * For a declined card, and for a page whose id we never saved. The key alone is not enough: the message must also
     * name the same order or purchase, so one can never settle the other.
     */
    private Optional<PaymentAttempt> byMetadata(JsonNode metadata) {
        String key = text(metadata, "idempotencyKey");
        Optional<PaymentAttempt> found;
        try {
            found = key == null ? Optional.empty() : attempts.findByKey(UUID.fromString(key));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return found.filter(attempt -> {
            boolean same = PaymentService.labelsOf(attempt).entrySet().stream()
                    .allMatch(ours -> ours.getValue().equals(text(metadata, ours.getKey())));
            if (!same) {
                log.error("A Stripe message has the key of payment {} but is about something else", attempt.paymentId());
            }
            return same;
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
