package com.roomscanner.cp.shared.partner.kafka;

import tools.jackson.databind.JsonNode;

/**
 * A message from the Provider Portal, already checked by {@link PartnerMessages#read}. {@code ok} is null on a request
 * and set on a reply; {@code error} is set only when {@code ok} is false.
 */
public record PartnerMessage(String messageId, String correlationId, String operation, Boolean ok, JsonNode data,
        PartnerError error) {

    public record PartnerError(String code, String message, JsonNode details) {
    }

    public boolean isFailure() {
        return Boolean.FALSE.equals(ok);
    }

    /**
     * INTERNAL: something broke on PP's side. That is no answer, because PP decided nothing and saved nothing, so a
     * request that must not get lost stays open and is sent again (Shared rules, part 3).
     */
    boolean isFault() {
        return isFailure() && "INTERNAL".equals(error.code());
    }
}
