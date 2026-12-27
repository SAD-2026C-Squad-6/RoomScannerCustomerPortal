package com.roomscanner.cp.shared.partner.kafka;

import static com.roomscanner.cp.review.api.ReviewReadErrorCode.*;

import com.roomscanner.cp.review.api.*;
import java.util.*;
import tools.jackson.databind.JsonNode;

/** Converts the two external §6 request shapes without Jackson's string/number coercion. */
final class RatingRequests {
    private RatingRequests() {}

    static Object answer(RatingReadApi ratings, PartnerMessage request, String key) {
        var data = request.data();
        if (!data.isObject() || data.hasNonNull("providerId") == data.hasNonNull("providerIds")) throw invalid();
        if (data.hasNonNull("providerIds")) {
            var ids = data.get("providerIds");
            if (!ids.isArray() || ids.isEmpty() || ids.size() > 50
                    || data.hasNonNull("commentsCursor") || data.hasNonNull("commentsLimit")) throw invalid();
            if (!Set.of(RatingScope.OVERALL).equals(scope(optional(data, "scope"))))
                throw new ReviewReadException(INVALID_SCOPE);
            var providers = new ArrayList<UUID>();
            for (var id : ids) providers.add(provider(id));
            return Map.of("providers", ratings.getOverallRatings(providers));
        }
        var id = provider(data.get("providerId"));
        if (!id.toString().equalsIgnoreCase(key)) throw invalid();
        var limit = optional(data, "commentsLimit");
        if (limit != null && (!limit.isIntegralNumber() || !limit.canConvertToInt()))
            throw new ReviewReadException(INVALID_COMMENTS_LIMIT);
        var cursor = optional(data, "commentsCursor");
        if (cursor != null && !cursor.isString()) throw new ReviewReadException(INVALID_CURSOR);
        return ratings.getRatingStats(new RatingStatsQuery(id, scope(optional(data, "scope")),
                cursor == null ? null : cursor.asString(), limit == null ? null : limit.intValue()));
    }

    private static JsonNode optional(JsonNode data, String name) {
        return data.hasNonNull(name) ? data.get(name) : null;
    }

    private static Set<RatingScope> scope(JsonNode value) {
        if (value == null) return null;
        if (!value.isArray() || value.isEmpty()) throw new ReviewReadException(INVALID_SCOPE);
        var result = EnumSet.noneOf(RatingScope.class);
        for (var item : value) {
            if (!item.isString()) throw new ReviewReadException(INVALID_SCOPE);
            try {
                result.add(RatingScope.valueOf(item.asString()));
            } catch (IllegalArgumentException e) {
                throw new ReviewReadException(INVALID_SCOPE);
            }
        }
        return result;
    }

    private static UUID provider(JsonNode node) {
        if (node.isString()) {
            try {
                UUID id = UUID.fromString(node.asString());
                if (id.toString().equalsIgnoreCase(node.asString())) return id;
            } catch (IllegalArgumentException ignored) {
                // Never put arbitrary partner input in a reply or exception.
            }
        }
        throw new ReviewReadException(INVALID_PROVIDER_ID);
    }

    private static ReviewReadException invalid() { return new ReviewReadException(INVALID_REQUEST); }
}
