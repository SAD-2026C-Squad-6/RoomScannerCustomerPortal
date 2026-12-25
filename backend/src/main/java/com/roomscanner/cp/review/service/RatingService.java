package com.roomscanner.cp.review.service;

import static com.roomscanner.cp.review.api.RatingScope.*;
import static com.roomscanner.cp.review.api.ReviewReadErrorCode.*;

import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.review.repository.*;
import com.roomscanner.cp.review.repository.RatingRepository.Aggregate;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

@Service
@Profile("reviews")
class RatingService implements RatingReadApi, BookingReviewReadApi {
    private final ShardDirectory shards;
    private final RatingRepository data;
    private final RatingCache cache;
    private final ReviewCursors cursors;

    RatingService(ShardDirectory shards, RatingRepository data, RatingCache cache, ReviewCursors cursors) {
        this.shards = shards;
        this.data = data;
        this.cache = cache;
        this.cursors = cursors;
    }

    @Override
    public List<ProviderRatingDto> getOverallRatings(List<UUID> providers) {
        if (providers == null || providers.isEmpty() || providers.size() > 50
                || new HashSet<>(providers).size() != providers.size()) throw new ReviewReadException(INVALID_REQUEST);
        if (providers.stream().anyMatch(Objects::isNull)) throw new ReviewReadException(INVALID_PROVIDER_ID);
        return guarded(() -> {
            var byId = new HashMap<UUID, RatingSummaryDto>();
            shards.groupByShard(providers).forEach((shard, ids) ->
                    byId.putAll(shards.read(shard, db -> data.overall(db, ids))));
            // Fill empty results only after every required shard has answered.
            var empty = new RatingSummaryDto(null, 0);
            return providers.stream().map(id -> new ProviderRatingDto(id, byId.getOrDefault(id, empty))).toList();
        });
    }

    private record Snapshot(Aggregate summary, boolean fill, List<RatingCommentDto> comments) {}

    @Override
    public RatingStatsDto getRatingStats(RatingStatsQuery q) {
        if (q == null || q.providerId() == null) throw new ReviewReadException(INVALID_PROVIDER_ID);
        if (q.scope() == null || q.scope().isEmpty()) throw new ReviewReadException(INVALID_SCOPE);
        int limit = q.commentsLimit() == null ? 20 : q.commentsLimit();
        if (limit < 1 || limit > 20) throw new ReviewReadException(INVALID_COMMENTS_LIMIT);
        boolean overall = q.scope().contains(OVERALL);
        if (!overall && q.commentsCursor() != null) throw new ReviewReadException(INVALID_CURSOR);
        UUID provider = q.providerId();
        String query = "comments:" + provider + ":" + EnumSet.copyOf(q.scope()) + ":" + limit;
        var before = cursors.read(q.commentsCursor(), query);
        Snapshot snapshot = guarded(() -> shards.read(shards.route(provider).number(), db -> {
            long version = data.version(db, provider);
            if (before != null && before.version() != version) throw new ReviewReadException(COMMENTS_CHANGED);
            var hit = version == 0 ? Optional.<Aggregate>empty() : cache.get(provider, version);
            Aggregate stats = hit.orElseGet(() -> data.calculate(db, provider, version));
            var comments = overall ? data.comments(db, provider, before == null ? null : before.time(),
                    before == null ? null : before.id(), limit + 1) : null;
            return new Snapshot(stats, hit.isEmpty(), comments);
        }));
        var aggregate = snapshot.summary();
        if (snapshot.fill() && aggregate.version() > 0) cache.put(aggregate);
        var categories = aggregate.categories();
        var selected = new SubcategoriesDto(q.scope().contains(SERVICE) ? categories.service() : null,
                q.scope().contains(FRIENDLINESS) ? categories.friendliness() : null,
                q.scope().contains(ROOM) ? categories.room() : null);
        var rows = snapshot.comments();
        String next = null;
        if (overall && rows.size() > limit) {
            rows = rows.subList(0, limit);
            var last = rows.getLast();
            next = cursors.issue(query, aggregate.version(), last.createdAt(), last.reviewId());
        }
        return new RatingStatsDto(provider, overall ? aggregate.overall() : null, selected,
                aggregate.overall().count(), rows, next);
    }

    @Override
    public List<BookingReviewLookupDto> findActiveReviews(BookingReviewQuery q) {
        if (q == null || q.customerId() == null || q.bookings() == null || q.bookings().size() > 100
                || new HashSet<>(q.bookings()).size() != q.bookings().size()) throw new ReviewReadException(INVALID_BOOKING_REVIEW_QUERY);
        for (var p : q.bookings()) {
            if (p.providerId() == null || p.bookingRef() == null || p.bookingRef().isBlank() || p.bookingRef().codePointCount(0, p.bookingRef().length()) > 64
                    || p.bookingRef().contains("\0"))
                throw new ReviewReadException(INVALID_BOOKING_REVIEW_QUERY);
        }
        return guarded(() -> {
            Map<Integer,List<BookingReviewKey>> groups = new HashMap<>();
            Map<UUID,Integer> routes = new HashMap<>();
            for (var p : q.bookings()) {
                int shard = routes.computeIfAbsent(p.providerId(), id -> shards.route(id).number());
                groups.computeIfAbsent(shard, ignored -> new ArrayList<>()).add(p);
            }
            Map<BookingReviewKey,UUID> active = new HashMap<>();
            groups.forEach((shard, keys) -> active.putAll(shards.read(shard, db -> data.active(db, q.customerId(), keys))));
            return q.bookings().stream().map(p -> new BookingReviewLookupDto(
                    p.providerId(), p.bookingRef(), active.get(p))).toList();
        });
    }

    private <T> T guarded(Supplier<T> action) {
        try {
            return action.get();
        } catch (DataAccessException | TransactionException failure) {
            throw new ReviewReadException(REVIEW_READ_UNAVAILABLE);
        }
    }
}
