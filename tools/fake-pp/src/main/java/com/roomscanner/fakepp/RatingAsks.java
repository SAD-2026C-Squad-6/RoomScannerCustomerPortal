package com.roomscanner.fakepp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * PP asks CP for rating statistics ({@code rating.stats.get} on {@code cp.requests}, contract 6b), when a tester asks
 * for it on the control page (plan §5). One provider, with its comments page by page, or up to 50 at once. CP's
 * replies on {@code cp.responses} are matched by {@code correlationId} and kept for {@code GET /fake/state}.
 */
@Component
class RatingAsks {

    static final String OPERATION = "rating.stats.get";
    static final int MAX_AT_ONCE = 50;
    private static final int KEEP = 50;

    private static final Logger log = LoggerFactory.getLogger(RatingAsks.class);

    private static final class Ask {
        final Map<String, Object> data;
        final boolean allPages;
        final int page;
        volatile String result = "WAITING";
        volatile JsonNode answer;

        Ask(Map<String, Object> data, boolean allPages, int page) {
            this.data = data;
            this.allPages = allPages;
            this.page = page;
        }
    }

    private final Publisher publisher;
    private final Fixtures fixtures;
    private final Map<String, Ask> asks = new LinkedHashMap<>();

    RatingAsks(Publisher publisher, Fixtures fixtures) {
        this.publisher = publisher;
        this.fixtures = fixtures;
    }

    /** One provider. {@code scope} empty means all; {@code commentsLimit} and {@code commentsCursor} may be null. */
    synchronized String one(String providerId, List<String> scope, Integer commentsLimit, String commentsCursor,
            boolean allPages) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("providerId", providerId);
        if (!scope.isEmpty()) {
            data.put("scope", scope);
        }
        if (commentsLimit != null) {
            data.put("commentsLimit", commentsLimit);
        }
        if (commentsCursor != null) {
            data.put("commentsCursor", commentsCursor);
        }
        return send(providerId, data, allPages, 1);
    }

    /**
     * Several providers, overall only (6b). {@code count} adds the fixtures' providers and then made-up ids (CP answers
     * those with no ratings) up to that number, so the limit of 50 can be tried.
     */
    synchronized String many(List<String> providerIds, int count) {
        List<String> ids = new ArrayList<>(providerIds);
        for (Fixtures.Provider provider : fixtures.providers()) {
            if (ids.size() >= count) {
                break;
            }
            if (!ids.contains(provider.providerId())) {
                ids.add(provider.providerId());
            }
        }
        while (ids.size() < count) {
            ids.add(UUID.randomUUID().toString());
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("providerIds", ids);
        data.put("scope", List.of("OVERALL"));
        return send(null, data, false, 1);
    }

    /** CP's reply. Follows {@code commentsCursor} to the last page when the ask said so. False if it isn't ours. */
    synchronized boolean reply(String correlationId, boolean ok, JsonNode answer) {
        Ask ask = asks.get(correlationId);
        if (ask == null) {
            log.warn("FAKE PP: a rating reply with a correlationId we never sent: {}", correlationId);
            return false;
        }
        ask.result = ok ? "OK" : "REFUSED " + answer.path("code").asString("");
        ask.answer = answer;
        log.info("FAKE PP: CP answered rating.stats.get {} (page {}): {}", correlationId, ask.page, ask.result);
        String cursor = answer.path("commentsCursor").asString(null);
        if (ok && ask.allPages && cursor != null && !cursor.isBlank()) {
            Map<String, Object> next = new LinkedHashMap<>(ask.data);
            next.put("commentsCursor", cursor);
            send((String) ask.data.get("providerId"), next, true, ask.page + 1);
        }
        return true;
    }

    synchronized List<Map<String, Object>> recent() {
        List<Map<String, Object>> list = new ArrayList<>();
        asks.forEach((id, ask) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("correlationId", id);
            row.put("page", ask.page);
            row.put("asked", ask.data);
            row.put("result", ask.result);
            row.put("answer", ask.answer);
            list.add(row);
        });
        return list;
    }

    private String send(String key, Map<String, Object> data, boolean allPages, int page) {
        String correlationId = publisher.ask(key, OPERATION, data);
        asks.put(correlationId, new Ask(data, allPages, page));
        while (asks.size() > KEEP) {
            asks.remove(asks.keySet().iterator().next());
        }
        return correlationId;
    }
}
