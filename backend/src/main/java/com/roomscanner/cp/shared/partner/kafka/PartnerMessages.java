package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.kafka.PartnerMessage.PartnerError;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Writes and reads the envelope around every Kafka message (External contract, "Kafka topics and envelope"). */
@Component
public class PartnerMessages {

    private static final String CP = "sea:cp";
    private static final String PP = "sea:pp";

    private final ObjectMapper json;
    private final Clock clock;

    @Autowired
    PartnerMessages(ObjectMapper json) {
        this(json, Clock.systemUTC());
    }

    PartnerMessages(ObjectMapper json, Clock clock) {
        this.json = json;
        this.clock = clock;
    }

    /** Our request. A resend must send this same text again, with the same ids. */
    public String request(String messageId, String correlationId, String operation, Object data) {
        ObjectNode message = envelope(messageId, correlationId, operation);
        message.set("data", json.valueToTree(data));
        return message.toString();
    }

    /** Our successful answer to a request from PP. */
    public String reply(PartnerMessage request, Object data) {
        ObjectNode message = replyTo(request, true);
        message.set("data", json.valueToTree(data));
        message.putNull("error");
        return message.toString();
    }

    /** Our answer when PP's request can't be done. */
    public String failure(PartnerMessage request, String code, String text) {
        return failure(request, code, text, null, null);
    }

    /** The same, naming the wrong field in {@code details[]}. */
    public String failure(PartnerMessage request, String code, String text, String field, String issue) {
        ObjectNode message = replyTo(request, false);
        message.putNull("data");
        ObjectNode error = message.putObject("error");
        error.put("code", code).put("message", text);
        ArrayNode details = error.putArray("details");
        if (field != null) {
            details.addObject().put("field", field).put("issue", issue);
        }
        return message.toString();
    }

    /** Reads a message from PP. Unknown extra fields are allowed; a broken envelope is refused. */
    public PartnerMessage read(String text) {
        JsonNode message = parse(text);
        if (!text(message, "schemaVersion").startsWith("1.")) {
            throw new BadPartnerMessageException("Unknown schemaVersion.");
        }
        if (!PP.equals(text(message, "source")) || !CP.equals(text(message, "target"))) {
            throw new BadPartnerMessageException("The message is not from PP to CP.");
        }
        JsonNode ok = message.path("ok");
        if (!ok.isMissingNode() && !ok.isBoolean()) {
            throw new BadPartnerMessageException("ok must be true or false.");
        }
        Boolean succeeded = ok.isBoolean() ? ok.asBoolean() : null;
        JsonNode error = message.path("error");
        PartnerError problem = Boolean.FALSE.equals(succeeded)
                ? new PartnerError(text(error, "code"), error.path("message").asString(""), error.path("details"))
                : null;
        return new PartnerMessage(text(message, "messageId"), text(message, "correlationId"),
                text(message, "operation"), succeeded, message.path("data"), problem);
    }

    private JsonNode parse(String text) {
        JsonNode message = null;
        if (text != null) {
            try {
                message = json.readTree(text);
            } catch (JacksonException e) {
                // Not passed on as the cause: Jackson's text can quote the message.
            }
        }
        if (message == null || !message.isObject()) {
            throw new BadPartnerMessageException("The message is not a JSON object.");
        }
        return message;
    }

    private static String text(JsonNode parent, String field) {
        JsonNode value = parent.path(field);
        if (!value.isString() || value.asString().isBlank()) {
            throw new BadPartnerMessageException("The field " + field + " is missing.");
        }
        return value.asString();
    }

    private ObjectNode replyTo(PartnerMessage request, boolean ok) {
        return envelope(UUID.randomUUID().toString(), request.correlationId(), request.operation()).put("ok", ok);
    }

    private ObjectNode envelope(String messageId, String correlationId, String operation) {
        return json.createObjectNode()
                .put("schemaVersion", "1.0")
                .put("messageId", messageId)
                .put("correlationId", correlationId)
                .put("operation", operation)
                .put("source", CP)
                .put("target", PP)
                .put("sentAt", clock.instant().toString());
    }
}
