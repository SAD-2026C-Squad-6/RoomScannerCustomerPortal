package com.roomscanner.cp.shared.partner.kafka;

import com.roomscanner.cp.shared.partner.BookingOutcomes;
import com.roomscanner.cp.shared.partner.kafka.PartnerMessage.PartnerError;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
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

    /**
     * Reads a message from PP. Unknown extra fields are allowed; a broken envelope or a field that is there twice is
     * refused, also a reply whose {@code ok}, {@code data} and {@code error} contradict each other. Null means the same
     * as left out, so an answer with {@code "ok": null} looks like a request: a listener for answers must refuse it when
     * {@code ok()} is null. What {@code data} holds is the caller's check too.
     *
     * @throws FieldTwiceException when only the content has a field twice, so PP can still get an answer
     */
    public PartnerMessage read(String text) {
        JsonNode message = parse(text);
        if (!text(message, "schemaVersion").startsWith("1.")) {
            throw new BadPartnerMessageException("Unknown schemaVersion.");
        }
        if (!PP.equals(text(message, "source")) || !CP.equals(text(message, "target"))) {
            throw new BadPartnerMessageException("The message is not from PP to CP.");
        }
        String correlationId = text(message, "correlationId");
        String operation = text(message, "operation");
        PartnerMessage checked;
        try {
            checked = checked(message, correlationId, operation);
        } catch (BadPartnerMessageException e) {
            // From here on we know which request it belongs to, so the listener can still close that one.
            throw new BadPartnerMessageException(e.getMessage(), correlationId, operation);
        }
        String twice = fieldTwice(text);
        if (twice != null) {
            throw new FieldTwiceException(new PartnerMessage(checked.messageId(), correlationId, operation, checked.ok(),
                    json.nullNode(), checked.error()), twice);
        }
        return checked;
    }

    private static PartnerMessage checked(JsonNode message, String correlationId, String operation) {
        String messageId = text(message, "messageId");
        checkSentAt(text(message, "sentAt"));
        JsonNode ok = message.path("ok");
        if (!isEmpty(ok) && !ok.isBoolean()) {
            throw new BadPartnerMessageException("ok must be true or false.");
        }
        Boolean succeeded = ok.isBoolean() ? ok.asBoolean() : null;
        JsonNode data = message.path("data");
        JsonNode error = message.path("error");
        PartnerError problem = null;
        if (Boolean.FALSE.equals(succeeded)) {
            if (!isEmpty(data)) {
                throw new BadPartnerMessageException("data must be null when ok is false.");
            }
            problem = problem(error);
        } else if (!isEmpty(error)) {
            throw new BadPartnerMessageException("error is set, but ok is not false.");
        } else if (Boolean.TRUE.equals(succeeded) && !data.isObject()) {
            throw new BadPartnerMessageException("data must be an object when ok is true.");
        }
        return new PartnerMessage(messageId, correlationId, operation, succeeded, data, problem);
    }

    /** Code and message are text, details is always a list of objects (External contract, "Shared common types"). */
    private static PartnerError problem(JsonNode error) {
        if (!error.isObject()) {
            throw new BadPartnerMessageException("error must be an object when ok is false.");
        }
        JsonNode code = error.path("code");
        if (!code.isString() || code.asString().isBlank()) {
            throw new BadPartnerMessageException("error.code is missing.");
        }
        JsonNode message = error.path("message");
        if (!message.isString()) {
            throw new BadPartnerMessageException("error.message is missing.");
        }
        JsonNode details = error.path("details");
        if (!details.isArray() || !details.valueStream().allMatch(JsonNode::isObject)) {
            throw new BadPartnerMessageException("error.details must be a list of objects.");
        }
        return new PartnerError(code.asString(), message.asString(), details);
    }

    private static void checkSentAt(String sentAt) {
        try {
            OffsetDateTime.parse(sentAt);
        } catch (DateTimeParseException e) {
            // Not passed on as the cause: its text quotes the value.
            throw new BadPartnerMessageException("The field sentAt is not a time with a time zone.");
        }
    }

    /** Left out means the same as null. */
    private static boolean isEmpty(JsonNode value) {
        return value.isMissingNode() || value.isNull();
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
        if (envelopeFields(text) != message.size()) {
            // Refused without naming a request: with two correlationIds it could be the wrong one.
            throw new BadPartnerMessageException("A field of the envelope is there twice.");
        }
        return message;
    }

    /** How many fields the envelope has in the text. The tree above has each name once. */
    private int envelopeFields(String text) {
        int fields = 0;
        try (JsonParser parser = json.createParser(text)) {
            parser.nextToken();
            while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                fields++;
                parser.nextToken();
                parser.skipChildren();
            }
        }
        return fields;
    }

    /**
     * The first field that is there twice, or null. JSON allows it, and Jackson keeps the last one without a word:
     * {@code "eligible": false, "eligible": true} would be a yes. We never choose one of the two.
     */
    private String fieldTwice(String text) {
        try (JsonParser parser = json.createParser(text)) {
            parser.nextToken();
            String field = fieldTwice(parser);
            return field != null && field.startsWith("data.") ? field.substring("data.".length()) : field;
        }
    }

    /** Looks at the value the parser stands on, and leaves it at the end of that value. */
    private static String fieldTwice(JsonParser parser) {
        if (parser.currentToken() == JsonToken.START_ARRAY) {
            while (parser.nextToken() != JsonToken.END_ARRAY) {
                String inside = fieldTwice(parser);
                if (inside != null) {
                    return inside;
                }
            }
        } else if (parser.currentToken() == JsonToken.START_OBJECT) {
            Set<String> names = new HashSet<>();
            while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                String name = parser.currentName();
                if (!names.add(name)) {
                    return printable(name);
                }
                parser.nextToken();
                String inside = fieldTwice(parser);
                if (inside != null) {
                    return printable(name) + "." + inside;
                }
            }
        }
        return null;
    }

    /** PP chooses the name, and it goes into our log and our database. */
    private static String printable(String name) {
        return name.replaceAll("\\p{Cntrl}", "?");
    }

    private static String text(JsonNode parent, String field) {
        JsonNode value = parent.path(field);
        if (!value.isString() || value.asString().isBlank()) {
            throw new BadPartnerMessageException("The field " + field + " is missing.");
        }
        String text = value.asString();
        // An id we can't save: with it every try would fail, and Kafka would give us the message again.
        if (PartnerInbox.hasZero(text)) {
            throw new BadPartnerMessageException("The field " + field + " has a zero character.");
        }
        if (text.length() > BookingOutcomes.LONGEST_ID) {
            throw new BadPartnerMessageException(
                    "The field " + field + " is longer than " + BookingOutcomes.LONGEST_ID + " characters.");
        }
        return text;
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
