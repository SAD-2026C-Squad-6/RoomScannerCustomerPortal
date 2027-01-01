package com.roomscanner.cp.review.repository;

import com.roomscanner.cp.review.api.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("reviews")
public class RatingRepository {
    public record Aggregate(UUID provider, long version, RatingSummaryDto overall, SubcategoriesDto categories) {}

    public Map<UUID, RatingSummaryDto> overall(JdbcTemplate db, List<UUID> providers) {
        var result = new HashMap<UUID, RatingSummaryDto>();
        var params = String.join(",", Collections.nCopies(providers.size(), "?"));
        db.query("""
                SELECT r.provider_id, sum(r.overall_stars), count(*), s.statistics_version
                FROM review r LEFT JOIN provider_review_state s USING (provider_id)
                WHERE r.provider_id IN (%s)
                GROUP BY r.provider_id, s.statistics_version
                """.formatted(params), rs -> {
            if (rs.getLong(4) < 1) throw new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE);
            long count = rs.getLong(3);
            result.put(UUID.fromString(rs.getString(1)), new RatingSummaryDto(mean(rs.getLong(2), count), count));
        }, providers.stream().map(UUID::toString).toArray());
        return result;
    }

    public long version(JdbcTemplate db, UUID provider) {
        return db.queryForObject("""
                SELECT coalesce((SELECT statistics_version FROM provider_review_state WHERE provider_id=?),0)
                """, Long.class, provider.toString());
    }

    // Count at each grain independently. Joining feedback to scores before summing would double-count mentions.
    public Aggregate calculate(JdbcTemplate db, UUID provider, long version) {
        String id = provider.toString();
        var overall = db.queryForObject("SELECT sum(overall_stars),count(*) FROM review WHERE provider_id=?",
                (rs, n) -> new RatingSummaryDto(mean(rs.getLong(1), rs.getLong(2)), rs.getLong(2)), id);
        Map<String, RatingSummaryDto> scores = new HashMap<>();
        db.query("SELECT category_code,sum(stars),count(*) FROM review_score WHERE provider_id=? GROUP BY category_code",
                rs -> { scores.put(rs.getString(1), new RatingSummaryDto(mean(rs.getLong(2), rs.getLong(3)), rs.getLong(3))); }, id);
        Map<String, List<FeedbackStatsDto>> feedback = new HashMap<>();
        db.query("""
                SELECT o.category_code,o.option_code,o.star_group,o.label,count(f.review_id)
                FROM feedback_option o LEFT JOIN review_feedback f ON f.provider_id=?
                    AND (o.category_code,o.star_group,o.slot)=(f.category_code,f.star_group,f.slot)
                GROUP BY o.category_code,o.option_code,o.label,o.star_group,o.slot
                ORDER BY o.category_code,CASE o.star_group WHEN 'LOW' THEN 1 WHEN 'MID' THEN 2 ELSE 3 END,o.slot
                """, rs -> {
            long count = rs.getLong(5);
            feedback.computeIfAbsent(rs.getString(1), key -> new ArrayList<>()).add(new FeedbackStatsDto(
                    rs.getString(2), starGroup(rs.getString(3)), rs.getString(4), count,
                    percent(count, overall.count())));
        }, id);
        var categories = new SubcategoriesDto(category("SERVICE", scores, feedback, overall.count()),
                category("FRIENDLINESS", scores, feedback, overall.count()),
                category("ROOM", scores, feedback, overall.count()));
        if (version == 0 && overall.count() != 0) throw new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE);
        return new Aggregate(provider, version, overall, categories);
    }

    private SubcategoryStatsDto category(String category, Map<String, RatingSummaryDto> scores,
                                         Map<String, List<FeedbackStatsDto>> options, long total) {
        var summary = scores.getOrDefault(category, new RatingSummaryDto(null, 0));
        var rows = options.getOrDefault(category, List.of());
        if (summary.count() != total || rows.size() != 6) throw new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE);
        return new SubcategoryStatsDto(summary.average(), total, rows);
    }

    private BigDecimal mean(long sum, long count) {
        return count == 0 ? null : BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP);
    }

    /** Our LOW, MID and HIGH as Team 11's ratings page names them. */
    static String starGroup(String group) {
        return switch (group) {
            case "LOW" -> "STARS_1_2";
            case "MID" -> "STAR_3";
            case "HIGH" -> "STARS_4_5";
            default -> throw new IllegalArgumentException("Unknown star group " + group);
        };
    }

    static BigDecimal percent(long count, long total) {
        return total == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(count).movePointRight(2)
                .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }

    public List<RatingCommentDto> comments(JdbcTemplate db, UUID provider, Instant before, UUID beforeId, int limit) {
        Timestamp time = before == null ? null : Timestamp.from(before);
        return db.query("""
                SELECT review_id,overall_stars,comment,created_at FROM review WHERE provider_id=?
                    AND comment IS NOT NULL AND comment ~ '[^[:space:]]'
                    AND (?::timestamptz IS NULL OR (created_at,review_id)<(?,?))
                ORDER BY created_at DESC, review_id DESC LIMIT ?
                """, (rs, n) -> new RatingCommentDto(rs.getObject(1, UUID.class), rs.getInt(2), rs.getString(3),
                rs.getTimestamp(4).toInstant()), provider.toString(), time, time, beforeId, limit);
    }

    public Map<BookingReviewKey, UUID> active(JdbcTemplate db, UUID owner, List<BookingReviewKey> pairs) {
        String tuples = String.join(",", Collections.nCopies(pairs.size(), "(?,?)"));
        List<Object> args = new ArrayList<>();
        args.add(owner);
        pairs.forEach(p -> { args.add(p.providerId().toString()); args.add(p.bookingRef()); });
        Map<BookingReviewKey, UUID> found = new HashMap<>();
        db.query("SELECT provider_id,booking_ref,review_id FROM review WHERE customer_id=? AND (provider_id,booking_ref) IN ("
                + tuples + ")", rs -> {
            found.put(new BookingReviewKey(UUID.fromString(rs.getString(1)), rs.getString(2)), rs.getObject(3, UUID.class));
        }, args.toArray());
        return found;
    }
}
