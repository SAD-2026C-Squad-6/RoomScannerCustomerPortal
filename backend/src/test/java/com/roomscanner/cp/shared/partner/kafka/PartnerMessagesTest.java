package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
    @ValueSource(strings = {
        "not json", "[]", "{}",
        // no correlationId
        "{\"schemaVersion\":\"1.0\",\"messageId\":\"m\",\"operation\":\"o\",\"source\":\"sea:pp\",\"target\":\"sea:cp\"}",
        // our own message coming back
        "{\"schemaVersion\":\"1.0\",\"messageId\":\"m\",\"correlationId\":\"c\",\"operation\":\"o\",\"source\":\"sea:cp\",\"target\":\"sea:pp\"}",
        // a version we don't know
        "{\"schemaVersion\":\"2.0\",\"messageId\":\"m\",\"correlationId\":\"c\",\"operation\":\"o\",\"source\":\"sea:pp\",\"target\":\"sea:cp\"}",
        // a failure that doesn't say why
        "{\"schemaVersion\":\"1.0\",\"messageId\":\"m\",\"correlationId\":\"c\",\"operation\":\"o\",\"source\":\"sea:pp\",\"target\":\"sea:cp\",\"ok\":false,\"error\":null}"
    })
    void aMessageThatBreaksTheContractIsRefusedWithoutQuotingIt(String text) {
        assertThatThrownBy(() -> messages.read(text)).isInstanceOf(BadPartnerMessageException.class)
                .hasNoCause().message().doesNotContain("not json");
    }

    @Test
    void anEmptyRecordIsRefused() {
        assertThatThrownBy(() -> messages.read(null)).isInstanceOf(BadPartnerMessageException.class);
    }
}
