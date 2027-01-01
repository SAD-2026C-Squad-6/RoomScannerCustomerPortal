package com.roomscanner.cp;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.bookingpayment.api.ReviewEligibility;
import com.roomscanner.cp.bookingpayment.repository.ReviewBookingRepository;
import com.roomscanner.cp.review.api.FeedbackStatsDto;
import com.roomscanner.cp.review.api.RatingReadApi;
import com.roomscanner.cp.review.api.RatingStatsDto;
import com.roomscanner.cp.review.api.RatingStatsQuery;
import com.roomscanner.cp.review.dto.ReviewData.Change;
import com.roomscanner.cp.review.dto.ReviewData.Review;
import com.roomscanner.cp.review.dto.ReviewData.Score;
import com.roomscanner.cp.review.dto.ReviewData.Scores;
import com.roomscanner.cp.review.repository.LocatorOutbox;
import com.roomscanner.cp.review.repository.ReviewRepository;
import com.roomscanner.cp.review.repository.ShardDirectory;
import com.roomscanner.cp.review.service.ReviewInternalApi;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

/**
 * The review test data (#138) on two empty shards. The expected numbers are in the seed-data plan
 * (docs/data/32-seed-data-plan.md section 7).
 */
@SpringBootTest(properties = {
        "REVIEW_DB_USER=test", "REVIEW_DB_PASSWORD=test",
        "cp.review.relay-delay-ms=3600000"}) // the test copies the reviews to the index itself
@Import(TestcontainersConfiguration.class)
@ActiveProfiles({"dev", "reviews"})
class ReviewSeedTest {

    private static final List<PostgreSQLContainer> SHARDS = List.of(
            new PostgreSQLContainer("postgres:17-alpine"), new PostgreSQLContainer("postgres:17-alpine"));
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withCommand("redis-server", "--requirepass", "test-only").withExposedPorts(6379);

    private static final UUID LIV = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID REVIEWER = UUID.fromString("10000000-0000-4000-8000-000000000007");
    private static final UUID HOTEL_2 = UUID.fromString("a0000000-0000-4000-8000-000000000002");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        SHARDS.forEach(PostgreSQLContainer::start);
        REDIS.start();
        for (String prefix : List.of("cp.redis.auth.", "cp.redis.cache.")) {
            registry.add(prefix + "host", REDIS::getHost);
            registry.add(prefix + "port", REDIS::getFirstMappedPort);
            registry.add(prefix + "password", () -> "test-only");
        }
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        registry.add("CP_REVIEW_CURSOR_KEY", () -> key);
    }

    @Autowired
    JdbcTemplate core;

    @Autowired
    ObjectMapper json;

    @Autowired
    ShardDirectory shards;

    @Autowired
    LocatorOutbox outbox;

    @Autowired
    RatingReadApi ratings;

    @Autowired
    ReviewInternalApi reviews;

    @Autowired
    ReviewBookingRepository bookings;

    @Autowired
    ReviewRepository repository;

    @BeforeEach
    void openTheShards() {
        // In Docker, LocalReviewDirectory saves these addresses.
        for (int no = 0; no < 2; no++) {
            var shard = SHARDS.get(no);
            core.update("INSERT INTO review_shard VALUES (?, ?, ?, ?, 'ACTIVE') ON CONFLICT DO NOTHING",
                    no, shard.getHost(), shard.getFirstMappedPort(), shard.getDatabaseName());
        }
        core.update("""
                INSERT INTO review_bucket_map SELECT i, i / 64, 1 FROM generate_series(0, 127) i ON CONFLICT DO NOTHING
                """);
        outbox.relay();
    }

    @Test
    void eachShardHasOnlyTheReviewsOfItsOwnHotels() {
        assertThat(reviewsPerHotel(shards, 0)).containsExactly("2: 4", "4: 3");
        assertThat(reviewsPerHotel(shards, 1)).containsExactly("1: 24", "3: 3");
        for (int no = 0; no < 2; no++) {
            int shard = no;
            for (String provider : shards.read(shard, db -> db.queryForList(
                    "SELECT provider_id FROM provider_review_state", String.class))) {
                assertThat(shards.route(UUID.fromString(provider)).number()).isEqualTo(shard);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
            // hotel, reviews, overall, service, friendliness, room
            "1, 24, 4.0, 3.9, 4.1, 3.9",
            "2,  4, 4.3, 4.3, 4.8, 3.8",
            "3,  3, 3.7, 3.7, 4.0, 3.0",
            "4,  3, 4.3, 4.0, 4.0, 4.7"})
    void theAveragesMatchThePlan(int hotel, long count, String overall, String service, String friendliness, String room) {
        RatingStatsDto stats = stats(hotel, null);
        assertThat(stats.totalReviews()).isEqualTo(count);
        assertThat(stats.overall().average()).isEqualByComparingTo(overall);
        assertThat(stats.subcategories().service().average()).isEqualByComparingTo(service);
        assertThat(stats.subcategories().friendliness().average()).isEqualByComparingTo(friendliness);
        assertThat(stats.subcategories().room().average()).isEqualByComparingTo(room);
    }

    @Test
    void hotelsWithoutReviewsHaveNoRating() {
        for (int hotel : List.of(5, 12)) {
            assertThat(stats(hotel, null).totalReviews()).isZero();
            assertThat(stats(hotel, null).overall().average()).isNull();
        }
    }

    @Test
    void theFirstHotelHasTwoPagesOfComments() {
        RatingStatsDto first = stats(1, null);
        assertThat(first.comments()).hasSize(20);
        RatingStatsDto second = stats(1, first.commentsCursor());
        assertThat(second.comments()).hasSize(2);
        assertThat(second.commentsCursor()).isNull();
    }

    @Test
    void theTickedOptionsAreCounted() {
        assertThat(stats(1, null).subcategories().service().feedback())
                .filteredOn(option -> option.optionCode().equals("SERVICE_HIGH_1")).singleElement()
                .satisfies(option -> {
                    assertThat(option.count()).isEqualTo(12);
                    assertThat(option.percent()).isEqualByComparingTo("50");
                });
        // Together, the four hotels use all 18 options.
        assertThat(List.of(1, 2, 3, 4).stream().map(hotel -> stats(hotel, null).subcategories())
                .flatMap(c -> List.of(c.service(), c.friendliness(), c.room()).stream())
                .flatMap(category -> category.feedback().stream())
                .filter(option -> option.count() > 0).map(FeedbackStatsDto::optionCode).distinct()).hasSize(18);
    }

    /** Team 11's ratings page puts each option under its stars, and hides one that names no group (contract 6b). */
    @Test
    void everyOptionNamesTheStarsItBelongsTo() {
        for (int read : List.of(1, 2)) { // the second time from the cache
            assertThat(json.valueToTree(stats(1, null)).at("/subcategories/room/feedback").valueStream()
                    .map(option -> option.path("optionCode").asString() + " " + option.path("starGroup").asString()))
                    .as("read " + read)
                    .containsExactly("ROOM_LOW_1 STARS_1_2", "ROOM_LOW_2 STARS_1_2", "ROOM_MID_1 STAR_3",
                            "ROOM_MID_2 STAR_3", "ROOM_HIGH_1 STARS_4_5", "ROOM_HIGH_2 STARS_4_5");
        }
    }

    @Test
    void livSeesTwoReviewsOneFromEachShard() {
        assertThat(reviews.mine(LIV, null).items()).extracting(Review::bookingRef)
                .containsExactly("bkg_seed_b09", "bkg_seed_b10");
        assertThat(core.queryForList("SELECT shard_no FROM review_locator WHERE customer_id = ? ORDER BY 1",
                Integer.class, LIV)).containsExactly(0, 1);
    }

    @Test
    void theDeletedReviewIsOnlyInTheArchive() {
        assertThat(core.queryForList("""
                SELECT record_state || ' ' || record_version || ' ' || count(*) FROM review_locator
                GROUP BY record_state, record_version ORDER BY 1
                """, String.class)).containsExactly("ACTIVE 1 34", "ARCHIVED 2 1");
        List<String> archived = shards.read(1, db ->
                db.queryForList("SELECT booking_ref FROM review_archive", String.class));
        assertThat(archived).containsExactly("bkg_seed_b46");

        var firstPage = reviews.mine(REVIEWER, null);
        var secondPage = reviews.mine(REVIEWER, firstPage.nextCursor());
        assertThat(firstPage.items().size() + secondPage.items().size()).isEqualTo(32);
        assertThat(firstPage.items()).extracting(Review::bookingRef).doesNotContain("bkg_seed_b46");
        assertThat(secondPage.items()).extracting(Review::bookingRef).doesNotContain("bkg_seed_b46");
    }

    @Test
    void everyReviewFitsItsBooking() {
        for (int shard = 0; shard < 2; shard++) {
            var rows = shards.read(shard, db -> db.queryForList("""
                    SELECT customer_id, booking_ref, provider_id, eligibility_snapshot->>'eligibleFrom' AS first_day,
                           eligibility_snapshot->>'timeZone' AS time_zone,
                           ((created_at AT TIME ZONE 'UTC')::date - 1)::text AS check_out
                    FROM review
                    UNION ALL
                    SELECT customer_id, booking_ref, provider_id, review_snapshot->'eligibility'->>'eligibleFrom',
                           review_snapshot->'eligibility'->>'timeZone',
                           ((review_snapshot->'review'->>'createdAt')::timestamptz AT TIME ZONE 'UTC')::date - 1 || ''
                    FROM review_archive
                    """));
            assertThat(rows).isNotEmpty().allSatisfy(row -> {
                String ref = (String) row.get("booking_ref");
                // The same check as when a customer writes a review.
                assertThat(bookings.matches((UUID) row.get("customer_id"), ref,
                        UUID.fromString((String) row.get("provider_id")), LocalDate.parse((String) row.get("first_day")),
                        (String) row.get("time_zone"))).as(ref).isTrue();
                assertThat(core.queryForObject("""
                        SELECT check_out::text FROM booking_order JOIN booking_mirror USING (order_id) WHERE booking_ref = ?
                        """, String.class, ref)).as(ref).isEqualTo(row.get("check_out"));
            });
        }
    }

    @Test
    void loadingTwiceChangesNothing() {
        for (int no = 0; no < 2; no++) {
            int shard = no;
            String before = contents(shards, shard);
            // Flyway forgets the seed file (it has no version), so a new start loads it again.
            assertThat(shards.<Integer>write(shard, db ->
                    db.update("DELETE FROM flyway_schema_history WHERE version IS NULL"))).isOne();
            var restarted = new ShardDirectory(core, "test", "test", true);
            try {
                assertThat(contents(restarted, shard)).isEqualTo(before);
                assertThat(seedFiles(restarted, shard)).isOne();
            } finally {
                restarted.close();
            }
        }
    }

    @Test
    void loadingAgainKeepsDeletedChangedAndReplacedReviews() throws Exception {
        var newScores = new Scores(new Score(1, List.of()), new Score(1, List.of()), new Score(1, List.of()));
        var change = new Change(1, "Written by the customer", newScores);
        onAnEmptyShard("loaded_again", () -> {
            String before = start(true, shard -> {
                shard.write(0, db -> {
                    // R1 is deleted, R26 is changed, and R27 is deleted and its booking gets another review.
                    repository.archive(db, LIV, repository.find(db, LIV, HOTEL_2, reviewId(1)).orElseThrow());
                    repository.update(db, repository.find(db, REVIEWER, HOTEL_2, reviewId(26)).orElseThrow(), change);
                    Review r27 = repository.find(db, REVIEWER, HOTEL_2, reviewId(27)).orElseThrow();
                    repository.archive(db, REVIEWER, r27);
                    var proof = new ReviewEligibility(r27.bookingRef(), REVIEWER, HOTEL_2, true, LocalDate.now(),
                            "Asia/Ho_Chi_Minh", null, Instant.now());
                    assertThat(repository.insert(db, UUID.randomUUID(), proof, change)).isTrue();
                    return db.update("DELETE FROM flyway_schema_history WHERE version IS NULL");
                });
                return contents(shard, 0);
            });
            start(true, shard -> {
                assertThat(seedFiles(shard, 0)).isOne(); // it was loaded again
                assertThat(shard.<String>read(0, db -> db.queryForObject("""
                        SELECT (SELECT count(*) FROM review WHERE review_id = ?) || ' active, '
                            || (SELECT count(*) FROM review_archive WHERE review_id = ?) || ' archived'
                        """, String.class, reviewId(1), reviewId(1)))).isEqualTo("0 active, 1 archived");
                assertThat(contents(shard, 0)).isEqualTo(before);
                return null;
            });
        });
    }

    @Test
    void aHotelThatAlreadyHasARowGetsTheRightVersion() throws Exception {
        onAnEmptyShard("hotel_row_first", () -> {
            start(false, shard -> shard.write(0, db -> {
                repository.lockProvider(db, HOTEL_2); // makes the row with version 0
                return null;
            }));
            Long version = start(true, shard -> shard.read(0, db -> db.queryForObject(
                    "SELECT statistics_version FROM provider_review_state WHERE provider_id = ?", Long.class,
                    HOTEL_2.toString())));
            assertThat(version).isEqualTo(4);
        });
    }

    @Test
    void aShardFilledLaterCountsFromTheDayOfTheBookings() throws Exception {
        LocalDate firstDay = firstDayOfR1(shards);
        String moveLoadingDay = """
                UPDATE flyway_schema_history SET installed_on = installed_on + ? * interval '1 day'
                WHERE script = 'R__seed_4_bookings.sql'
                """;
        assertThat(core.update(moveLoadingDay, -3)).isOne(); // as if core was filled three days before the shard
        try {
            onAnEmptyShard("filled_later", () ->
                    assertThat(start(true, ReviewSeedTest::firstDayOfR1)).isEqualTo(firstDay.minusDays(3)));
        } finally {
            core.update(moveLoadingDay, 3);
        }
    }

    @Test
    void aSeededShardStillOpensWithoutTheTestData() {
        var withoutSeed = new ShardDirectory(core, "test", "test", false);
        try {
            assertThat(reviewsPerHotel(withoutSeed, 0)).containsExactly("2: 4", "4: 3");
        } finally {
            withoutSeed.close();
        }
    }

    /** Runs the test while shard 0 is a new, empty database, so the other tests keep their reviews. */
    private void onAnEmptyShard(String database, Runnable test) throws Exception {
        var container = SHARDS.getFirst();
        assertThat(container.execInContainer("createdb", "-U", "test", database).getExitCode()).isZero();
        core.update("UPDATE review_shard SET database_name = ? WHERE shard_no = 0", database);
        try {
            test.run();
        } finally {
            core.update("UPDATE review_shard SET database_name = ? WHERE shard_no = 0", container.getDatabaseName());
        }
    }

    /** Opens the shards as a new start of the backend does, with or without the test reviews. */
    private <T> T start(boolean seed, Function<ShardDirectory, T> work) {
        var directory = new ShardDirectory(core, "test", "test", seed);
        try {
            return work.apply(directory);
        } finally {
            directory.close();
        }
    }

    /** The first day of the stay that review R1 is about. */
    private static LocalDate firstDayOfR1(ShardDirectory directory) {
        return LocalDate.parse(directory.read(0, db -> db.queryForObject(
                "SELECT eligibility_snapshot->>'eligibleFrom' FROM review WHERE review_id = ?", String.class, reviewId(1))));
    }

    private static UUID reviewId(int no) {
        return UUID.fromString("50000000-0000-4000-8000-%012d".formatted(no));
    }

    private RatingStatsDto stats(int hotel, String cursor) {
        return ratings.getRatingStats(new RatingStatsQuery(
                UUID.fromString("a0000000-0000-4000-8000-%012d".formatted(hotel)), null, cursor, 20));
    }

    /** For example "1: 24", the last digit of the hotel's ID and its number of reviews. */
    private static List<String> reviewsPerHotel(ShardDirectory directory, int shard) {
        return directory.read(shard, db -> db.queryForList("""
                SELECT right(provider_id, 1) || ': ' || count(*) FROM review GROUP BY provider_id ORDER BY provider_id
                """, String.class));
    }

    /** The number of rows in every table the seed file fills. */
    private static String contents(ShardDirectory directory, int shard) {
        return directory.read(shard, db -> db.queryForObject("""
                SELECT concat_ws(' ', (SELECT sum(statistics_version) FROM provider_review_state),
                                 (SELECT count(*) FROM review), (SELECT count(*) FROM review_score),
                                 (SELECT count(*) FROM review_feedback), (SELECT count(*) FROM review_archive),
                                 (SELECT count(*) FROM review_outbox))
                """, String.class));
    }

    private static int seedFiles(ShardDirectory directory, int shard) {
        return directory.read(shard, db -> db.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version IS NULL", Integer.class));
    }
}
