package com.roomscanner.cp.review.repository;

import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.review.dto.ReviewData.*;
import com.roomscanner.cp.review.repository.ReviewIndex.Event;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
@Profile("reviews")
public class ReviewRepository {
    private final ObjectMapper json;
    private final LocatorOutbox outbox;

    public ReviewRepository(ObjectMapper json, LocatorOutbox outbox) {
        this.json = json;
        this.outbox = outbox;
    }

    public void lockProvider(JdbcTemplate db, UUID provider) {
        db.update("INSERT INTO provider_review_state(provider_id) VALUES(?) ON CONFLICT DO NOTHING", provider.toString());
        db.queryForObject("SELECT statistics_version FROM provider_review_state WHERE provider_id=? FOR UPDATE",
                Long.class, provider.toString());
    }

    public boolean insert(JdbcTemplate db, UUID id, ReviewEligibility proof, Change change) {
        int count = db.update("""
                INSERT INTO review(review_id,provider_id,customer_id,booking_ref,overall_stars,comment,eligibility_snapshot)
                VALUES(?,?,?,?,?,?,?::jsonb) ON CONFLICT (provider_id,booking_ref) DO NOTHING
                """, id, proof.providerId().toString(), proof.customerId(), proof.bookingRef(), change.overall(),
                change.comment(), json.writeValueAsString(proof));
        if (count == 0) return false;
        scores(db, id, proof.providerId(), change.scores());
        return true;
    }

    public void update(JdbcTemplate db, Review prior, Change change) {
        db.update("""
                UPDATE review SET overall_stars=?, comment=?, record_version=record_version+1, updated_at=now()
                WHERE provider_id=? AND review_id=?
                """, change.overall(), change.comment(), prior.providerId().toString(), prior.reviewId());
        db.update("DELETE FROM review_score WHERE provider_id=? AND review_id=?",
                prior.providerId().toString(), prior.reviewId());
        scores(db, prior.reviewId(), prior.providerId(), change.scores());
    }

    private void scores(JdbcTemplate db, UUID id, UUID provider, Scores values) {
        var byCategory = Map.of("SERVICE", values.service(), "FRIENDLINESS", values.friendliness(), "ROOM", values.room());
        byCategory.forEach((category, score) -> {
            db.update("INSERT INTO review_score(provider_id,review_id,category_code,stars) VALUES (?,?,?,?)",
                    provider.toString(), id, category, score.stars());
            for (String code : score.feedbackOptions()) {
                int count = db.update("""
                        INSERT INTO review_feedback(provider_id,review_id,category_code,star_group,slot)
                        SELECT ?,?,category_code,star_group,slot FROM feedback_option
                        WHERE option_code=? AND category_code=?
                        """, provider.toString(), id, code, category);
                if (count != 1) throw new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE);
            }
        });
    }

    public Optional<Review> find(JdbcTemplate db, UUID owner, UUID provider, UUID id) {
        return db.query("""
                SELECT r.*, (
                    SELECT jsonb_object_agg(lower(s.category_code),
                        jsonb_build_object('stars',s.stars,'feedbackOptions',coalesce((
                            SELECT jsonb_agg(o.option_code ORDER BY f.slot)
                            FROM review_feedback f JOIN feedback_option o USING(category_code,star_group,slot)
                            WHERE (f.provider_id,f.review_id,f.category_code) =
                                  (s.provider_id,s.review_id,s.category_code)), '[]'::jsonb)))
                    FROM review_score s WHERE (s.provider_id,s.review_id)=(r.provider_id,r.review_id)
                ) AS scores
                FROM review r WHERE r.provider_id=? AND r.review_id=? AND r.customer_id=?
                """, (rs, n) -> new Review(id, rs.getLong("record_version"), provider, rs.getString("booking_ref"),
                        rs.getInt("overall_stars"), rs.getString("comment"),
                        json.readValue(rs.getString("scores"), Scores.class),
                        rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant()),
                provider.toString(), id, owner).stream().findFirst();
    }

    public void archive(JdbcTemplate db, UUID owner, Review current) {
        db.update("""
                INSERT INTO review_archive(provider_id,review_id,customer_id,booking_ref,review_snapshot)
                SELECT provider_id,review_id,customer_id,booking_ref,
                       jsonb_build_object('review',?::jsonb,'eligibility',eligibility_snapshot)
                FROM review WHERE provider_id=? AND review_id=? AND customer_id=?
                """, json.writeValueAsString(current), current.providerId().toString(), current.reviewId(), owner);
        db.update("DELETE FROM review WHERE provider_id=? AND review_id=? AND customer_id=?",
                current.providerId().toString(), current.reviewId(), owner);
    }

    public void changed(JdbcTemplate db, UUID owner, Review review, boolean archived) {
        db.update("""
                UPDATE provider_review_state SET statistics_version=statistics_version+1 WHERE provider_id=?
                """, review.providerId().toString());
        outbox.enqueue(db, new Event(review.reviewId(), owner, review.providerId(), review.bookingRef(),
                archived ? review.version() + 1 : review.version(), archived ? "ARCHIVED" : "ACTIVE", review.createdAt()));
    }
}
