package com.roomscanner.fakepp;

import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The envelope around every message (External contract, "Kafka topics and envelope"). The fake writes as PP,
 * {@code source: "sea:pp"}, but every {@code messageId} it makes starts with {@code fake-}, so a stray one is easy to
 * spot (plan §7 point 4).
 */
@Component
class Envelope {

    static final String CP = "sea:cp";
    static final String PP = "sea:pp";

    /** A request from CP. {@code data} is never null: a missing body reads as an empty object. */
    record Request(String messageId, String correlationId, String operation, JsonNode data) {
    }

    private final ObjectMapper json;
    private final Clock clock;

    @Autowired
    Envelope(ObjectMapper json) {
        this(json, Clock.systemUTC());
    }

    Envelope(ObjectMapper json, Clock clock) {
        this.json = json;
        this.clock = clock;
    }

    /** @throws IllegalArgumentException when the text is not a request from CP to PP */
    Request read(String text) {
        JsonNode message;
        try {
            message = json.readTree(text == null ? "" : text);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("not JSON");
        }
        if (message == null || !message.isObject()) {
            throw new IllegalArgumentException("not a JSON object");
        }
        if (!required(message, "schemaVersion").startsWith("1.")) {
            throw new IllegalArgumentException("unknown schemaVersion");
        }
        if (!CP.equals(required(message, "source")) || !PP.equals(required(message, "target"))) {
            throw new IllegalArgumentException("not from sea:cp to sea:pp");
        }
        JsonNode data = message.path("data");
        return new Request(required(message, "messageId"), required(message, "correlationId"),
                required(message, "operation"), data.isObject() ? data : json.createObjectNode());
    }

    /** A message PP starts itself (an outcome, a payout, a request to CP), in PP's envelope. */
    String request(String messageId, String correlationId, String operation, Object data) {
        ObjectNode message = envelope(messageId, correlationId, operation);
        message.set("data", json.valueToTree(data));
        return message.toString();
    }

    /** A reply under another operation name: {@code event.favorited} is answered by {@code event.notification}. */
    String reply(Request request, String operation, Object data) {
        ObjectNode message = envelope("fake-" + UUID.randomUUID(), request.correlationId(), operation).put("ok", true);
        message.set("data", json.valueToTree(data));
        message.putNull("error");
        return message.toString();
    }

    String failure(Request request, String operation, String code, String text) {
        ObjectNode message = envelope("fake-" + UUID.randomUUID(), request.correlationId(), operation).put("ok", false);
        message.putNull("data");
        ObjectNode error = message.putObject("error");
        error.put("code", code).put("message", text);
        error.putArray("details");
        return message.toString();
    }

    String reply(Request request, Object data) {
        ObjectNode message = replyTo(request, true);
        message.set("data", json.valueToTree(data));
        message.putNull("error");
        return message.toString();
    }

    String failure(Request request, String code, String text) {
        return failure(request, new PartnerFailure(code, text));
    }

    String failure(Request request, PartnerFailure refusal) {
        ObjectNode message = replyTo(request, false);
        message.putNull("data");
        ObjectNode error = message.putObject("error");
        error.put("code", refusal.code()).put("message", refusal.getMessage());
        ArrayNode details = error.putArray("details");
        for (PartnerFailure.Detail detail : refusal.details()) {
            details.addObject().put("field", detail.field()).put("issue", detail.issue());
        }
        return message.toString();
    }

    <T> T body(Request request, Class<T> type) {
        try {
            return json.treeToValue(request.data(), type);
        } catch (DatabindException e) {
            // Names the field whose value has the wrong type, for example a date that isn't one.
            String field = e.getPath().stream().map(JacksonException.Reference::getPropertyName)
                    .filter(name -> name != null).reduce((a, b) -> a + "." + b).orElse("data");
            throw PartnerFailure.invalid(field, "invalid", "The request body doesn't fit the contract.");
        } catch (JacksonException e) {
            throw PartnerFailure.invalid("data", "invalid", "The request body doesn't fit the contract.");
        }
    }

    private ObjectNode replyTo(Request request, boolean ok) {
        return envelope("fake-" + UUID.randomUUID(), request.correlationId(), request.operation()).put("ok", ok);
    }

    private ObjectNode envelope(String messageId, String correlationId, String operation) {
        return json.createObjectNode()
                .put("schemaVersion", "1.0")
                .put("messageId", messageId)
                .put("correlationId", correlationId)
                .put("operation", operation)
                .put("source", PP)
                .put("target", CP)
                .put("sentAt", clock.instant().toString());
    }

    private static String required(JsonNode message, String field) {
        JsonNode value = message.path(field);
        if (!value.isString() || value.asString().isBlank()) {
            throw new IllegalArgumentException("the field " + field + " is missing");
        }
        return value.asString();
    }
}
