package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.partner.kafka.PartnerMessage.PartnerError;
import com.roomscanner.cp.shared.partner.kafka.SavedRequests.SavedRequest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Asks PP a question over Kafka and waits for the reply that carries the same {@code correlationId}. The only place
 * that knows how long a customer waits and which error they get.
 */
@Component
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class PartnerCalls {

    /** How long a customer waits before seeing PARTNER_TIMEOUT (External contract, "Resend and repeats"). */
    private static final Duration WAIT = Duration.ofSeconds(5);

    private static final Logger log = LoggerFactory.getLogger(PartnerCalls.class);

    private record Waiting(String operation, CompletableFuture<PartnerMessage> reply) {
    }

    private final SavedRequests requests;
    private final PartnerMessages messages;
    private final PartnerSender sender;
    private final BookingMessages bookings;
    // The customers waiting right now, by correlationId. A restart empties it; the saved requests stay.
    private final Map<UUID, Waiting> waiting = new ConcurrentHashMap<>();

    PartnerCalls(SavedRequests requests, PartnerMessages messages, PartnerSender sender, BookingMessages bookings) {
        this.requests = requests;
        this.messages = messages;
        this.sender = sender;
        this.bookings = bookings;
    }

    /**
     * The {@code data} of PP's reply, or an {@code ApiException}: 504 PARTNER_TIMEOUT after 5 s, 502
     * PARTNER_UNAVAILABLE when Kafka is down or the reply can't be used, or PP's own refusal. After a 504 or 502 the resend job still tries again.
     */
    JsonNode ask(String operation, String aggregateType, Object data) {
        UUID id = UUID.randomUUID();
        long deadline = System.nanoTime() + WAIT.toNanos();
        SavedRequest request = requests.save(id, operation, aggregateType,
                messages.request(UUID.randomUUID().toString(), id.toString(), operation, data));

        // In the map before we send, or a very fast reply would find nobody waiting.
        CompletableFuture<PartnerMessage> reply = new CompletableFuture<>();
        waiting.put(id, new Waiting(operation, reply));
        try {
            sender.send(PartnerTopics.PP_REQUESTS, request.key(), request.message()).whenComplete((sent, failure) -> {
                if (failure != null) {
                    reply.completeExceptionally(failure);
                }
            });
            PartnerMessage answer = reply.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (answer.isFailure()) {
                throw refusal(operation, answer.error());
            }
            return answer.data();
        } catch (TimeoutException e) {
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT",
                    "The accommodation partner did not answer in time. Please try again.");
        } catch (ExecutionException e) {
            log.warn("{} {} could not be sent, or its answer can't be used", operation, id, e.getCause());
            throw unavailable();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } finally {
            waiting.remove(id);
        }
    }

    @KafkaListener(topics = PartnerTopics.PP_RESPONSES)
    void onReply(String text) {
        PartnerMessage reply;
        UUID id;
        try {
            reply = messages.read(text);
            id = UUID.fromString(reply.correlationId());
        } catch (BadPartnerMessageException e) {
            log.warn("Can't use a message on {}: {}", PartnerTopics.PP_RESPONSES, e.getMessage());
            onUnusable(e);
            return;
        } catch (IllegalArgumentException e) {
            log.warn("Ignored a reply whose correlationId isn't ours");
            return;
        }
        if (reply.ok() == null) {
            log.warn("Ignored reply {}: ok is missing", id);
            return;
        }
        if (BookingMessages.CREATE.equals(reply.operation())) {
            bookings.onReply(id, reply); // nobody waits for this one
            return;
        }
        // First the customer, then the table: if the database fails here, Kafka gives us the reply again.
        Waiting customer = waiting.get(id);
        if (customer != null && customer.operation().equals(reply.operation())) {
            customer.reply().complete(reply);
        }
        if (!requests.markReplied(id, reply.operation())) {
            log.debug("Reply {} ({}) was repeated, late or not ours", id, reply.operation());
        }
    }

    /** An answer that breaks the contract is still an answer: nobody waits longer, and we don't ask again. */
    private void onUnusable(BadPartnerMessageException e) {
        UUID id;
        try {
            id = UUID.fromString(String.valueOf(e.correlationId()));
        } catch (IllegalArgumentException notOurs) {
            return;
        }
        if (BookingMessages.CREATE.equals(e.operation())) {
            bookings.onUnusable(id); // nobody waits for this one
            return;
        }
        Waiting customer = waiting.get(id);
        if (customer != null && customer.operation().equals(e.operation())) {
            customer.reply().completeExceptionally(e);
        }
        requests.markReplied(id, e.operation());
    }

    static ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "PARTNER_UNAVAILABLE",
                "The accommodation partner is not available. Please try again later.");
    }

    /** The refusals a question can get (External contract, "Error codes in partner replies"). */
    private static ApiException refusal(String operation, PartnerError error) {
        return switch (error.code()) {
            case "NOT_FOUND" -> new ApiException(HttpStatus.NOT_FOUND, CommonErrorCodes.NOT_FOUND, error.message());
            case "INSUFFICIENT_AVAILABILITY" ->
                    new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_AVAILABILITY", error.message());
            // One code for "fix your input", whether CP or PP found the problem.
            case "INVALID_REQUEST" -> new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                    "Some fields are not valid.", issues(error.details()));
            default -> {
                log.warn("PP refused {} with an unexpected code: {}", operation, error.code());
                yield unavailable();
            }
        };
    }

    private static List<FieldIssue> issues(JsonNode details) {
        List<FieldIssue> issues = new ArrayList<>();
        for (JsonNode detail : details) {
            issues.add(new FieldIssue(detail.path("field").asString(""), detail.path("issue").asString("")));
        }
        return issues;
    }
}
