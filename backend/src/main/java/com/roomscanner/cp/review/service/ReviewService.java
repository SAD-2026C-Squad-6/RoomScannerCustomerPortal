package com.roomscanner.cp.review.service;

import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.review.dto.ReviewData.*;
import com.roomscanner.cp.review.repository.*;
import com.roomscanner.cp.review.repository.ReviewIndex.Position;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@Profile("reviews")
class ReviewService implements ReviewInternalApi {
    private static final Set<String> DENIALS = Set.of("STAY_NOT_STARTED","BOOKING_CANCELLED","NOT_CONFIRMED","NOT_OWNER");
    private final BookingPaymentApi bookings;
    private final ShardDirectory shards;
    private final ReviewRepository reviews;
    private final ReviewIndex index;
    private final LocatorOutbox outbox;
    private final ReviewCursors cursors;
    private final Clock clock;

    ReviewService(BookingPaymentApi bookings, ShardDirectory shards, ReviewRepository reviews,
                  ReviewIndex index, LocatorOutbox outbox, ReviewCursors cursors, Clock clock) {
        this.clock = clock;
        this.bookings = bookings;
        this.shards = shards;
        this.reviews = reviews;
        this.index = index;
        this.outbox = outbox;
        this.cursors = cursors;
    }

    private ReviewEligibility verify(UUID owner, Create input) {
        ReviewEligibility d;
        try {
            d = bookings.checkReviewEligibility(owner, input.bookingRef());
        } catch (ApiException reply) {
            if ("NOT_FOUND".equals(reply.code())) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Booking unavailable.");
            if ("PARTNER_TIMEOUT".equals(reply.code())) throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT", "Partner timed out.");
            throw unavailable();
        }
        if (d == null || !owner.equals(d.customerId()) || !input.bookingRef().equals(d.bookingRef())
                || d.eligible() == null || d.checkedAt() == null || d.providerId() == null
                || d.eligibleFrom() == null || d.timeZone() == null
                || !ZoneId.getAvailableZoneIds().contains(d.timeZone())) throw unavailable();
        var zone = ZoneId.of(d.timeZone());
        boolean beforeStay;
        try {
            beforeStay = d.checkedAt().atZone(zone).toLocalDate().isBefore(d.eligibleFrom());
        } catch (DateTimeException invalidTimestamp) {
            throw unavailable();
        }
        if (!d.eligible()) {
            if (d.reason() == null || !DENIALS.contains(d.reason())
                    || ("STAY_NOT_STARTED".equals(d.reason()) && !beforeStay)) throw unavailable();
            throw new ApiException(HttpStatus.FORBIDDEN, "REVIEW_NOT_ELIGIBLE", "This booking cannot be reviewed.",
                    List.of(new FieldIssue("bookingRef", d.reason())));
        }
        // A future partner timestamp cannot move the local opening of a review forward.
        if (d.reason() != null || beforeStay || LocalDate.now(clock.withZone(zone)).isBefore(d.eligibleFrom()))
            throw unavailable();
        if (!input.providerId().equals(d.providerId())) throw new ApiException(HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED", "Check provider.", List.of(new FieldIssue("providerId", "booking_provider_mismatch")));
        return d;
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "REVIEW_ELIGIBILITY_UNAVAILABLE", "Cannot confirm eligibility.");
    }

    @Override
    public Review create(UUID owner, Create request) {
        var proof = verify(owner, request);
        UUID id = UUID.randomUUID();
        return write(proof.providerId(), id, db -> {
            if (!reviews.insert(db, id, proof, request.change())) {
                throw new ApiException(HttpStatus.CONFLICT, "REVIEW_EXISTS", "This booking has an active review.");
            }
            return saved(db, owner, proof.providerId(), id);
        });
    }

    @Override
    public Review edit(UUID owner, UUID id, Edit change) {
        Position p = index.owned(owner, id).orElseThrow(this::missing);
        return write(p.provider(), id, db -> {
            Review current = reviews.find(db, owner, p.provider(), id).orElseThrow(this::missing);
            if (change.version() != current.version()) {
                throw new ApiException(HttpStatus.CONFLICT, "VERSION_CONFLICT", "Reload this review and try again.");
            }
            reviews.update(db, current, change.apply(current));
            return saved(db, owner, p.provider(), id);
        });
    }

    private Review saved(JdbcTemplate db, UUID owner, UUID provider, UUID id) {
        Review saved = reviews.find(db, owner, provider, id).orElseThrow(this::missing);
        reviews.changed(db, owner, saved, false);
        return saved;
    }

    @Override
    public void archive(UUID owner, UUID id) {
        Position p = index.owned(owner, id).orElseThrow(this::missing);
        write(p.provider(), id, db -> {
            Review current = reviews.find(db, owner, p.provider(), id).orElseThrow(this::missing);
            reviews.archive(db, owner, current);
            reviews.changed(db, owner, current, true);
            return null;
        });
    }

    private <T> T write(UUID provider, UUID id, Function<JdbcTemplate,T> change) {
        var route = shards.route(provider);
        if (!route.writable()) throw new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE);
        T result = shards.write(route.number(), db -> {
            reviews.lockProvider(db, provider);
            return change.apply(db);
        });
        outbox.flush(route.number(), id);
        return result;
    }

    private ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "REVIEW_NOT_FOUND", "Review not found.");
    }

    @Override
    public Page mine(UUID owner, String cursor) {
        String query = "mine:created:" + owner;
        var before = cursors.read(cursor, query);
        var candidates = index.page(owner, before == null ? null : before.time(),
                before == null ? null : before.id(), 21);
        List<Review> found = new ArrayList<>();
        for (Position p : candidates.stream().limit(20).toList()) {
            int shard = shards.route(p.provider()).number();
            shards.read(shard, db -> reviews.find(db, owner, p.provider(), p.id())).ifPresent(found::add);
        }
        String next = candidates.size() <= 20 ? null : cursors.issue(query, 0,
                candidates.get(19).createdAt(), candidates.get(19).id());
        return new Page(found, next, null);
    }
}
