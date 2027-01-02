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
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;

/**
 * Asks PP a question over Kafka and waits for the reply that carries the same {@code correlationId}. The only place
 * that knows how long a customer waits and which error they get.
 */
@Component
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class PartnerCalls {

    /** The longest a customer waits before seeing PARTNER_TIMEOUT, our save and send included (External contract, "Resend and repeats"). */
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
     * PARTNER_UNAVAILABLE when Kafka is down or the reply can't be used, or PP's own refusal. A request
     * that got no reply stays saved, and the resend job sends it again.
     *
     * <p>Not allowed inside a transaction: the caller would hold a database connection while it waits for PP.
     *
     * @param key the message key (#37 §5), or null for a question that stands on its own: then it is the question's id
     */
    JsonNode ask(String operation, String aggregateType, String key, Object data) {
        // Checked here, because the save runs on another thread and can't see the caller's transaction.
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalTransactionStateException("Ask PP before or after the transaction, not inside it.");
        }
        UUID id = UUID.randomUUID();
        String messageKey = key == null ? id.toString() : key;
        String message = messages.request(UUID.randomUUID().toString(), id.toString(), operation, data);

        // In the map before we send, or a very fast reply would find nobody waiting.
        CompletableFuture<PartnerMessage> reply = new CompletableFuture<>();
        waiting.put(id, new Waiting(operation, reply));
        try {
            // On its own thread, so a slow database or broker can't keep the customer longer than the 5 s.
            Thread.startVirtualThread(() -> saveAndSend(id, operation, aggregateType, messageKey, message, reply));
            PartnerMessage answer = reply.get(WAIT.toMillis(), TimeUnit.MILLISECONDS);
            if (answer.isFailure()) {
                throw refusal(operation, answer.error());
            }
            return answer.data();
        } catch (TimeoutException e) {
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT",
                    "The accommodation partner did not answer in time. Please try again.");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof DataAccessException ourDatabase) {
                throw ourDatabase; // our own failure, so not "the partner is not available"
            }
            log.warn("{} {} could not be sent, or its answer can't be used", operation, id, e.getCause());
            throw unavailable();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } finally {
            waiting.remove(id);
        }
    }

    /** Also when the save took so long that the customer has left: the answer then only closes the request. */
    private void saveAndSend(UUID id, String operation, String aggregateType, String key, String message,
            CompletableFuture<PartnerMessage> reply) {
        try {
            SavedRequest request = requests.save(id, operation, aggregateType, key, message);
            sender.send(PartnerTopics.PP_REQUESTS, request.key(), request.message()).whenComplete((sent, failure) -> {
                if (failure != null) {
                    reply.completeExceptionally(failure);
                }
            });
        } catch (RuntimeException e) {
            reply.completeExceptionally(e);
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
            // Fine for a request, so read() allows it. For an answer it means we can't use it.
            log.warn("Can't use reply {}: ok is missing", id);
            onUnusable(new BadPartnerMessageException("ok is missing.", reply.correlationId(), reply.operation()));
            return;
        }
        if (BookingMessages.OPERATIONS.contains(reply.operation())) {
            bookings.onReply(id, reply); // nobody waits for these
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
        if (BookingMessages.OPERATIONS.contains(e.operation())) {
            bookings.onUnusable(id, e.operation()); // nobody waits for these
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
            // SOLD_OUT is PP's own name for it at the quote (their code, 1 Jan).
            case "INSUFFICIENT_AVAILABILITY", "SOLD_OUT" ->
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
