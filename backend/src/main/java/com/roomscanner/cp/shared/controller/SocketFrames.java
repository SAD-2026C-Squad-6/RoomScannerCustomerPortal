package com.roomscanner.cp.shared.controller;

import com.roomscanner.cp.eventnotification.api.NotificationView;
import java.time.Instant;
import java.util.Map;
import org.springframework.web.socket.TextMessage;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

/** Only two client messages. Never deserialize client data into a notification or principal. */
final class SocketFrames {
    private static final JsonMapper CLIENT = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private final ObjectMapper json;

    SocketFrames(ObjectMapper json) { this.json = json; }

    record Input(String token, boolean pong) {}

    Input read(String wire) {
        JsonNode frame = CLIENT.readTree(wire);
        if (frame == null || !frame.isObject() || !frame.path("type").isString()) return null;
        String type = frame.get("type").asString();
        if ("pong".equals(type) && frame.size() == 1) return new Input(null,true);
        if (!"auth".equals(type) || frame.size()!=2 || !frame.path("accessToken").isString()) return null;
        return new Input(frame.get("accessToken").asString(), false);
    }

    TextMessage ready(Instant expiry) {
        return new TextMessage(json.writeValueAsBytes(Map.of("type","auth.ok","expiresAt",expiry.toString())));
    }

    TextMessage notice(NotificationView value) {
        return new TextMessage(json.writeValueAsBytes(Map.of("type","notification.created","notification",value)));
    }
}
