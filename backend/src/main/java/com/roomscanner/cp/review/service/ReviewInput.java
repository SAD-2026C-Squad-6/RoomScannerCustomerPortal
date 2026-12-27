package com.roomscanner.cp.review.service;

import com.roomscanner.cp.review.dto.ReviewData.*;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

/** Strict JSON shape: no string-to-int conversion and no implicit nulling on PATCH-like PUTs. */
public final class ReviewInput {
    private static final Pattern WORD = Pattern.compile("(?U)\\S+");

    private ReviewInput() {}

    public static Create create(JsonNode body) {
        shape(body, "providerId", "bookingRef", "overall", "comment", "subcategories");
        String ref = text(body, "bookingRef");
        // A new browser submission can become a partner message key. Never rewrite the reference.
        if (ref.isBlank() || ref.codePointCount(0, ref.length()) > 64 || ref.codePoints().anyMatch(Character::isISOControl)) {
            throw invalid("bookingRef");
        }
        UUID provider = uuid(text(body, "providerId"));
        return new Create(provider, ref, new Change(stars(body, "overall"), comment(body), scores(body)));
    }

    public static Edit edit(JsonNode body) {
        shape(body, "version", "overall", "comment", "subcategories");
        var v = body.path("version");
        if (body.size() < 2) throw invalid("version");
        if (!v.isIntegralNumber() || !v.canConvertToLong() || v.asLong() <= 0) throw invalid("version");
        return new Edit(v.asLong(), body.has("overall") ? stars(body, "overall") : null,
                body.has("comment"), comment(body), body.has("subcategories") ? scores(body) : null);
    }

    public static UUID uuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            if (id.toString().equalsIgnoreCase(value)) return id;
        } catch (IllegalArgumentException ignored) { }
        throw invalid("providerId");
    }

    private static void shape(JsonNode node, String... names) {
        if (node == null || !node.isObject() || !Set.of(names).containsAll(node.propertyNames())) {
            throw invalid(names[0]);
        }
    }

    private static String text(JsonNode node, String field) {
        if (!node.path(field).isString()) throw invalid(field);
        return node.get(field).asString();
    }

    private static int stars(JsonNode node, String field) {
        JsonNode v = node.path(field);
        if (!v.isIntegralNumber() || !v.canConvertToInt() || v.asInt() < 1 || v.asInt() > 5) throw invalid(field);
        return v.asInt();
    }

    private static String comment(JsonNode body) {
        if (!body.hasNonNull("comment")) return null;
        String value = text(body, "comment");
        if (value.contains("\0") || WORD.matcher(value).results().limit(1001).count() > 1000) throw invalid("comment");
        return WORD.matcher(value).find() ? value : null;
    }

    private static Scores scores(JsonNode body) {
        var node = body.path("subcategories");
        shape(node, "service", "friendliness", "room");
        return new Scores(score(node, "service"), score(node, "friendliness"), score(node, "room"));
    }

    private static Score score(JsonNode scores, String name) {
        var value = scores.path(name);
        shape(value, "stars", "feedbackOptions");
        int n = stars(value, "stars");
        String group = n <= 2 ? "LOW" : n == 3 ? "MID" : "HIGH";
        String prefix = name.toUpperCase(Locale.ROOT) + "_" + group + "_";
        var options = value.path("feedbackOptions");
        if (!options.isArray() || options.size() > 2) throw invalid(name);
        Set<String> selected = new LinkedHashSet<>();
        for (var code : options) {
            if (!code.isString() || !Set.of(prefix + 1, prefix + 2).contains(code.asString())
                    || !selected.add(code.asString())) throw invalid(name);
        }
        return new Score(n, List.copyOf(selected));
    }

    private static ApiException invalid(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Check review fields.",
                List.of(new FieldIssue(field, "invalid")));
    }
}
