package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class PartnerMessagesTest {

    private final ObjectMapper json = JsonMapper.builder().build();
    private final PartnerMessages messages = new PartnerMessages(json,
            Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneOffset.UTC));

    private static final String RATING_REQUEST = """
            { "schemaVersion": "1.0", "messageId": "msg_r201", "correlationId": "req_rating_8f2a",
              "operation": "rating.stats.get", "source": "sea:pp", "target": "sea:cp",
              "sentAt": "2027-03-02T10:15:00Z", "data": { "providerId": "p1" }, "newField": 1 }""";

    @Test
    void aRequestHasTheContractsFieldsAndNoReplyFields() {
        JsonNode request = json.readTree(
                messages.request("m1", "c1", "catalogue.search", Map.of("cityId", "VN-HCM")));
        assertThat(request).isEqualTo(json.readTree("""
                { "schemaVersion": "1.0", "messageId": "m1", "correlationId": "c1", "operation": "catalogue.search",
                  "source": "sea:cp", "target": "sea:pp", "sentAt": "2027-01-10T09:00:00Z",
                  "data": { "cityId": "VN-HCM" } }"""));
    }

    @Test
    void aReplyRepeatsTheCorrelationIdAndOperationUnderItsOwnMessageId() {
        JsonNode reply = json.readTree(messages.reply(messages.read(RATING_REQUEST), Map.of("count", 3)));
        assertThat(reply.get("correlationId").asString()).isEqualTo("req_rating_8f2a");
        assertThat(reply.get("operation").asString()).isEqualTo("rating.stats.get");
        assertThat(reply.get("messageId").asString()).isNotEqualTo("msg_r201").isNotBlank();
        assertThat(reply.get("source").asString()).isEqualTo("sea:cp");
        assertThat(reply.get("ok").asBoolean()).isTrue();
        assertThat(reply.get("error").isNull()).isTrue();
        assertThat(reply.at("/data/count").asInt()).isEqualTo(3);
    }

    @Test
    void aFailureCarriesTheErrorAndNullData() {
        JsonNode reply = json.readTree(
                messages.failure(messages.read(RATING_REQUEST), "INVALID_REQUEST", "Unknown scope."));
        assertThat(reply.get("ok").asBoolean()).isFalse();
        assertThat(reply.get("data").isNull()).isTrue();
        assertThat(reply.get("error")).isEqualTo(json.readTree("""
                { "code": "INVALID_REQUEST", "message": "Unknown scope.", "details": [] }"""));
    }

    @Test
    void partnersRepliesAreRead() {
        PartnerMessage failed = messages.read("""
                { "schemaVersion": "1.0", "messageId": "msg_b303", "correlationId": "c2", "operation": "booking.create",
                  "source": "sea:pp", "target": "sea:cp", "sentAt": "2027-03-05T04:00:03Z", "ok": false, "data": null,
                  "error": { "code": "QUOTE_EXPIRED", "message": "Too late.", "details": [] } }""");
        assertThat(failed.isFailure()).isTrue();
        assertThat(failed.error().code()).isEqualTo("QUOTE_EXPIRED");
        assertThat(messages.read(RATING_REQUEST).data().get("providerId").asString()).isEqualTo("p1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "[]", "{}"})
    void aMessageThatBreaksTheContractIsRefusedWithoutQuotingIt(String text) {
        assertThatThrownBy(() -> messages.read(text)).isInstanceOf(BadPartnerMessageException.class)
                .hasNoCause().message().doesNotContain("not json");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', emptyValue = "", value = {
        "messageId     | ''          | The field messageId is missing.",
        "correlationId | ''          | The field correlationId is missing.",
        "operation     | \" \"       | The field operation is missing.",
        "messageId     | \"m\\u0000\" | The field messageId has a zero character.",
        "correlationId | \"c\\u0000\" | The field correlationId has a zero character.",
        "operation     | \"o\\u0000\" | The field operation has a zero character.",
        "source        | \"sea:cp\"  | The message is not from PP to CP.", // our own message coming back
        "target        | \"sea:pp\"  | The message is not from PP to CP.",
        "schemaVersion | \"2.0\"     | Unknown schemaVersion."})
    void aBrokenEnvelopeIsRefused(String field, String value, String why) {
        assertThatThrownBy(() -> messages.read(reply(true, field, value)))
                .isInstanceOf(BadPartnerMessageException.class).hasMessage(why);
    }

    /** We save it as part of a key, which has a limit. */
    @Test
    void anIdMayHave512Characters() {
        String longest = "m".repeat(512);
        assertThat(messages.read(reply(true, "messageId", "\"" + longest + "\"")).messageId()).isEqualTo(longest);
        assertThatThrownBy(() -> messages.read(reply(true, "messageId", "\"m" + longest + "\"")))
                .isInstanceOf(BadPartnerMessageException.class)
                .hasMessage("The field messageId is longer than 512 characters.");
    }

    /** Java counts an emoji as two. The rule counts characters, as Team 11's database does (Minh, #152 review). */
    @Test
    void anEmojiInAnIdIsOneCharacter() {
        String longest = "\uD83D\uDE00".repeat(512);
        assertThat(messages.read(reply(true, "messageId", "\"" + longest + "\"")).messageId()).isEqualTo(longest);
        assertThatThrownBy(() -> messages.read(reply(true, "messageId", "\"m" + longest + "\"")))
                .isInstanceOf(BadPartnerMessageException.class);
    }

    // ---- sentAt, and a reply whose ok, data and error contradict each other (Minh, #141 review)

    /** A good reply with one part replaced, or removed when {@code value} is empty. */
    private static String reply(boolean ok, String field, String value) {
        var parts = new LinkedHashMap<String, String>();
        parts.put("schemaVersion", "\"1.0\"");
        parts.put("messageId", "\"m\"");
        parts.put("correlationId", "\"c\"");
        parts.put("operation", "\"catalogue.search\"");
        parts.put("source", "\"sea:pp\"");
        parts.put("target", "\"sea:cp\"");
        parts.put("sentAt", "\"2027-01-10T09:00:01Z\"");
        parts.put("ok", String.valueOf(ok));
        parts.put("data", ok ? "{\"providers\":[]}" : "null");
        parts.put("error", ok ? "null" : "{\"code\":\"NOT_FOUND\",\"message\":\"No such room.\",\"details\":[]}");
        parts.compute(field, (name, old) -> value.isEmpty() ? null : value);
        return parts.entrySet().stream().map(part -> "\"" + part.getKey() + "\":" + part.getValue())
                .collect(Collectors.joining(",", "{", "}"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', emptyValue = "", value = {
        "true  | sentAt | ''                       | sentAt",
        "true  | sentAt | null                     | sentAt",
        "true  | sentAt | 1799571601               | sentAt",
        "true  | sentAt | \"yesterday\"            | sentAt",
        "true  | sentAt | \"2027-01-10T09:00:01\"  | sentAt", // no time zone
        "false | sentAt | ''                       | sentAt",
        "true  | ok     | \"true\"                 | ok",
        "false | ok     | ''                       | ok", // an error, but not said to be a reply
        "true  | data   | ''                       | data",
        "true  | data   | null                     | data",
        "true  | data   | []                       | data",
        "true  | data   | \"done\"                 | data",
        "true  | error  | {\"code\":\"X\",\"message\":\"m\",\"details\":[]} | error",
        "false | data   | {\"bookingRef\":\"b\"}   | data",
        "false | error  | ''                       | error",
        "false | error  | null                     | error",
        "false | error  | \"NOT_FOUND\"            | error",
        "false | error  | {\"message\":\"m\",\"details\":[]}                        | error.code",
        "false | error  | {\"code\":\" \",\"message\":\"m\",\"details\":[]}         | error.code",
        "false | error  | {\"code\":\"X\",\"details\":[]}                           | error.message",
        "false | error  | {\"code\":\"X\",\"message\":7,\"details\":[]}             | error.message",
        "false | error  | {\"code\":\"X\",\"message\":\"m\"}                        | error.details",
        "false | error  | {\"code\":\"X\",\"message\":\"m\",\"details\":{}}         | error.details",
        "false | error  | {\"code\":\"X\",\"message\":\"m\",\"details\":[\"cityId\"]} | error.details"})
    void aReplyThatBreaksTheContractIsRefusedAndNamesTheField(boolean ok, String field, String value, String named) {
        assertThatThrownBy(() -> messages.read(reply(ok, field, value))).isInstanceOf(BadPartnerMessageException.class)
                .hasMessageContaining(named + " ");
    }

    /** So its listener can stop waiting, or stop asking again, instead of treating it as no answer at all. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', emptyValue = "", value = {"sentAt | ''", "ok | 1", "data | null", "error | {}"})
    void aBrokenReplyStillSaysWhichRequestItAnswers(String field, String value) {
        BadPartnerMessageException refused = catchThrowableOfType(BadPartnerMessageException.class,
                () -> messages.read(reply(true, field, value)));
        assertThat(refused.correlationId()).isEqualTo("c");
        assertThat(refused.operation()).isEqualTo("catalogue.search");
    }

    // ---- JSON allows a field twice, and Jackson would silently keep the last one (Minh, #154 review)

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"eligible":false,"eligible":true,"reason":null}    | eligible
            {"eligible":true,"eligible":false,"reason":null}    | eligible
            {"eligible":true,"eligible":true}                   | eligible
            {"providers":[{"name":"a"},{"name":"b","name":"c"}]} | providers.name
            {"a":[[],[{"b":{"c":[1]}},{"b":{"c":1,"c":[]}}]]}   | a.b.c
            """)
    void aFieldThatIsThereTwiceIsRefused(String data, String field) {
        FieldTwiceException refused = catchThrowableOfType(FieldTwiceException.class,
                () -> messages.read(reply(true, "data", data)));
        assertThat(refused.field()).isEqualTo(field);
        assertThat(refused.envelope().data().isNull()).as("nobody can use one of the values").isTrue();
        assertThat(refused).hasMessage("A field is there twice.").hasNoCause();
        assertThat(refused.correlationId()).as("its listener can stop waiting").isEqualTo("c");
        assertThat(refused.operation()).isEqualTo("catalogue.search");
    }

    /** With two correlationIds nobody knows which request it answers, so it must not close one of them. */
    @ParameterizedTest
    @ValueSource(strings = {"\"correlationId\":\"other\"", "\"operation\":\"booking.create\"", "\"ok\":false"})
    void anEnvelopeFieldThatIsThereTwiceNamesNoRequest(String second) {
        String reply = reply(true, "ok", "true");
        BadPartnerMessageException refused = catchThrowableOfType(BadPartnerMessageException.class,
                () -> messages.read(reply.substring(0, reply.length() - 1) + "," + second + "}"));
        assertThat(refused).hasMessage("A field of the envelope is there twice.").hasNoCause();
        assertThat(refused.correlationId()).isNull();
    }

    @Test
    void theSameNameInDifferentObjectsIsFine() {
        assertThat(messages.read(reply(true, "data", "{\"ok\":1,\"providers\":[{\"name\":\"a\"},{\"name\":\"a\"}]}")).data()
                .path("providers").size()).isEqualTo(2);
    }

    @Test
    void aMessageThatIsNotForUsNamesNoRequest() {
        BadPartnerMessageException refused = catchThrowableOfType(BadPartnerMessageException.class,
                () -> messages.read(reply(true, "source", "\"sea:cp\"")));
        assertThat(refused.correlationId()).isNull();
        assertThat(refused.operation()).isNull();
    }

    @Test
    void moreThanTheContractAsksForIsFine() {
        PartnerMessage found = messages.read(reply(true, "tookMs", "12"));
        assertThat(found.ok()).isTrue();
        assertThat(found.data().has("providers")).isTrue();
        assertThat(found.error()).isNull();
        assertThat(messages.read(reply(true, "error", "")).ok()).isTrue(); // left out means the same as null
        assertThat(messages.read(reply(true, "sentAt", "\"2027-01-10T16:00:01.25+07:00\"")).ok()).isTrue();

        PartnerMessage refused = messages.read(reply(false, "error", """
                {"code":"INVALID_REQUEST","message":"","details":[{"field":"cityId","issue":"unknown","hint":"x"}],"trace":"t"}"""));
        assertThat(refused.error().code()).isEqualTo("INVALID_REQUEST");
        assertThat(refused.error().details().get(0).get("field").asString()).isEqualTo("cityId");
        assertThat(messages.read(reply(false, "data", "")).isFailure()).isTrue();
    }

    /** Java often writes a field it doesn't use as null. A request has no ok and no error, so null must not stop it. */
    @Test
    void aRequestMayCarryItsUnusedFieldsAsNull() {
        PartnerMessage request = messages.read(
                RATING_REQUEST.replace("\"data\":", "\"ok\": null, \"error\": null, \"data\":"));
        assertThat(request.ok()).isNull();
        assertThat(request.error()).isNull();
        assertThat(request.data().path("providerId").asString()).isEqualTo("p1");
    }

    /** read() can't tell it from a request, so the listener for the answers refuses it: ok() is null there too. */
    @Test
    void anAnswerWithOkNullIsReadAsOneWithoutOk() {
        assertThat(messages.read(reply(true, "ok", "null")).ok()).isNull();
        assertThat(messages.read(reply(true, "ok", "")).ok()).isNull();
        // With an error it is still refused: a request never has one.
        assertThatThrownBy(() -> messages.read(reply(false, "ok", "null")))
                .isInstanceOf(BadPartnerMessageException.class).hasMessageContaining("ok ");
    }

    /** The listener answers these itself with INVALID_REQUEST, so it must still get to see them. */
    @Test
    void aRequestWithoutDataIsLeftToItsListener() {
        assertThat(messages.read(RATING_REQUEST.replace("\"data\": { \"providerId\": \"p1\" },", "")).data()
                .path("providerId").isMissingNode()).isTrue();
    }

    @Test
    void anEmptyRecordIsRefused() {
        assertThatThrownBy(() -> messages.read(null)).isInstanceOf(BadPartnerMessageException.class);
    }
}
