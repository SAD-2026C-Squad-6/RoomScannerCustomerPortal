package com.roomscanner.cp.review.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.account.api.SessionLookup;
import com.roomscanner.cp.bookingpayment.dto.BookingSummary;
import com.roomscanner.cp.bookingpayment.service.BookingReadInternalApi;
import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.review.dto.ReviewData.*;
import com.roomscanner.cp.review.repository.*;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.SavedBookings;
import com.roomscanner.cp.shared.partner.StubAnswers;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
        "cp.auth.origin=https://portal.test", "cp.review.relay-delay-ms=500",
        "REVIEW_DB_USER=test", "REVIEW_DB_PASSWORD=test"})
@ActiveProfiles({"test", "reviews"})
@Import(TestcontainersConfiguration.class)
class ReviewFlowTest {
    static final List<PostgreSQLContainer> SHARDS = List.of(
            new PostgreSQLContainer("postgres:17-alpine"), new PostgreSQLContainer("postgres:17-alpine"));
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withCommand("redis-server", "--requirepass", "test-only").withExposedPorts(6379);
    static final UUID OWNER = UUID.randomUUID();
    static final UUID A = UUID.fromString("00000000-0000-4000-8000-000000000001");
    static final UUID B = UUID.fromString("00000000-0000-4000-8000-000000000002");
    static final Instant FIRST = Instant.parse("2026-12-18T17:00:00Z");
    static final Set<RatingScope> ALL = EnumSet.allOf(RatingScope.class);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        SHARDS.forEach(PostgreSQLContainer::start);
        REDIS.start();
        for (String prefix : List.of("cp.redis.auth.", "cp.redis.cache.")) {
            registry.add(prefix + "host", REDIS::getHost);
            registry.add(prefix + "port", REDIS::getFirstMappedPort);
            registry.add(prefix + "password", () -> "test-only");
        }
        for (var key : List.of("cp.auth.access-key", "cp.auth.passport-key", "CP_REVIEW_CURSOR_KEY")) {
            byte[] bytes = new byte[32];
            new java.security.SecureRandom().nextBytes(bytes);
            String value = Base64.getEncoder().encodeToString(bytes);
            registry.add(key, () -> value);
        }
    }

    @MockitoBean PartnerClient eligibility;
    @MockitoBean SessionLookup sessions;
    @Autowired AccessTokens tokens;
    @Autowired ReviewInternalApi reviews;
    @Autowired RatingReadApi ratings;
    @Autowired BookingReviewReadApi bookings;
    @Autowired BookingReadInternalApi pages;
    @MockitoSpyBean ReviewIndex index;
    @Autowired ShardDirectory shards;
    @Autowired JdbcTemplate core;
    @Autowired @Qualifier(RedisConfig.CACHE) StringRedisTemplate cache;
    @Autowired ObjectMapper json;
    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy filters;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filters).build();
        core.update("INSERT INTO country(country_code,name) VALUES('VN','Vietnam') ON CONFLICT DO NOTHING");
        core.update("""
                INSERT INTO account(account_id,email_normalized,calling_code,national_number,auth_method,role,status,activated_at)
                VALUES (?,'user@example.test','+84','912345678','SSO','CUSTOMER','ACTIVE',now()) ON CONFLICT DO NOTHING
                """, OWNER);
        core.update("INSERT INTO customer(customer_id,residence_country_code,birthday) VALUES (?,'VN','1999-01-01') ON CONFLICT DO NOTHING", OWNER);
        for (int i=0; i<2; i++) {
            var shard = SHARDS.get(i);
            core.update("""
                    INSERT INTO review_shard VALUES (?,?,?,?,'ACTIVE')
                    ON CONFLICT (shard_no) DO UPDATE SET status='ACTIVE'
                    """, i, shard.getHost(), shard.getFirstMappedPort(), shard.getDatabaseName());
            shards.write(i, db -> db.update("TRUNCATE provider_review_state,review_outbox CASCADE"));
        }
        core.update("INSERT INTO review_bucket_map SELECT i,i/64,1 FROM generate_series(0,127) i ON CONFLICT DO NOTHING");
        core.update("TRUNCATE booking_mirror CASCADE");
        cache.delete(cache.keys("rating:*"));
    }

    Create request(UUID provider, String ref, int overall, String comment, int service, String... feedback) {
        var extra = new Score(2, List.of());
        return new Create(provider, ref, new Change(overall, comment,
                new Scores(new Score(service, List.of(feedback)), extra, extra)));
    }

    PartnerClient.Eligibility proof(UUID provider, String ref, Instant checked) {
        return new PartnerClient.Eligibility(ref, OWNER, provider, true,
                LocalDate.of(2026,12,19), "Asia/Ho_Chi_Minh", null, checked);
    }

    void saveBooking(UUID provider, String ref) {
        // The FK needs an order. This fixture pairs an accepted order with a confirmed booking.
        core.update("""
                WITH booked AS (
                    INSERT INTO booking_order (customer_id, provider_id, room_id, quote_id, quote_expires_at,
                            check_in, check_out, property_time_zone, quantity, adults, children, membership_at_quote,
                            subtotal_minor, total_minor, currency, room_snapshot, status, created_at)
                    SELECT ?, ?, 'room-test', ?, '2026-12-10 01:15Z', '2026-12-19', '2026-12-21',
                           'Asia/Ho_Chi_Minh', 1, 1, 0, 'STANDARD', 14000, 14000, 'USD', '{}',
                           'ACCEPTED', '2026-12-10 01:00Z'
                    WHERE NOT EXISTS (SELECT 1 FROM booking_mirror WHERE booking_ref = ?)
                    RETURNING order_id
                )
                INSERT INTO booking_mirror (booking_ref, order_id, booking_status, partner_version,
                                            original_payment_ref, confirmed_at)
                SELECT ?, order_id, 'CONFIRMED', 1, ?, '2026-12-10 01:30Z' FROM booked
                """, OWNER, provider.toString(), UUID.randomUUID().toString(), ref, ref, "test-payment-" + ref);
    }

    void allow(UUID provider, String ref) {
        saveBooking(provider, ref);
        when(eligibility.reviewEligibility(OWNER, ref)).thenReturn(proof(provider, ref, FIRST));
    }

    Review add(UUID provider, String ref, int overall, String comment, int service, String... feedback) {
        allow(provider, ref);
        return reviews.create(OWNER, request(provider, ref, overall, comment, service, feedback));
    }

    RatingStatsDto stats(String cursor) {
        return ratings.getRatingStats(new RatingStatsQuery(A, ALL, cursor, 1));
    }

    @Test
    void batchProjectsOnlyOverallInRequestOrderAcrossBothShards() {
        add(A, "a", 5, "Nice stay", 4, "SERVICE_HIGH_1");
        add(A, "b", 4, null, 3);
        add(A, "c", 4, null, 3);
        add(A, "d", 4, null, 3);
        add(B, "e", 1, null, 3);
        var ids = new ArrayList<>(List.of(B, UUID.randomUUID(), A));
        while (ids.size() < 50) ids.add(UUID.randomUUID());
        var batch = ratings.getOverallRatings(ids);
        assertThat(batch).extracting(ProviderRatingDto::providerId).containsExactlyElementsOf(ids);
        assertThat(batch.getFirst().overall().average()).isEqualByComparingTo("1.0");
        assertThat(batch.get(1).overall()).isEqualTo(new RatingSummaryDto(null, 0));
        assertThat(batch.get(2).overall().average()).isEqualByComparingTo("4.3");
        assertThat(batch.get(2).overall().count()).isEqualTo(4);
        ids.add(UUID.randomUUID());
        assertThatThrownBy(() -> ratings.getOverallRatings(ids)).hasMessage("INVALID_REQUEST");
        assertThatThrownBy(() -> ratings.getOverallRatings(List.of(A, A))).hasMessage("INVALID_REQUEST");
    }

    @Test
    void missingRouteForOneProviderInvalidatesWholeBatch() {
        core.update("DELETE FROM review_bucket_map WHERE bucket=?", ShardDirectory.bucket(A));
        try {
            assertThatThrownBy(() -> ratings.getOverallRatings(List.of(B, A))).hasMessage("REVIEW_READ_UNAVAILABLE");
        } finally {
            core.update("INSERT INTO review_bucket_map VALUES (?,1,1)", ShardDirectory.bucket(A));
        }
    }

    @Test
    void aggregatesUseAllActiveReviewsAndCommentsStayOutOfCache() {
        assertThat(ShardDirectory.bucket(A)).isEqualTo(113);
        assertThat(ShardDirectory.bucket(B)).isEqualTo(57);
        assertThat(stats(null).overall().average()).isNull();
        assertThat(stats(null).comments()).isEmpty();
        add(A, "a", 5, "Nice stay", 4, "SERVICE_HIGH_1");
        add(A, "b", 1, null, 5, "SERVICE_HIGH_1","SERVICE_HIGH_2");
        var c = add(A, "c", 3, "Helpful staff", 3);
        var page = stats(null);
        assertThat(page.overall().average()).isEqualByComparingTo("3.0");
        var service = page.subcategories().service();
        assertThat(service.average()).isEqualByComparingTo("4.0");
        assertThat(service.feedback()).hasSize(6);
        assertThat(service.feedback().get(4).percent()).isEqualByComparingTo("66.7");
        assertThat(service.feedback().get(5).percent()).isEqualByComparingTo("33.3");
        String key = "rating:" + A + ":3";
        assertThat(cache.getExpire(key)).isBetween(1L,60L);
        assertThat(cache.opsForValue().get(key)).doesNotContain("Helpful staff");
        assertThat(page.commentsCursor()).isNotNull();
        assertThat(stats(page.commentsCursor()).comments().getFirst().comment()).isEqualTo("Nice stay");
        assertThatThrownBy(() -> stats("bad")).isInstanceOf(ReviewReadException.class);
        cache.opsForValue().set(key, "broken");
        assertThat(stats(null).totalReviews()).isEqualTo(3);
        reviews.archive(OWNER, c.reviewId());
        assertThatThrownBy(() -> stats(page.commentsCursor())).isInstanceOfSatisfying(ReviewReadException.class,
                ex -> assertThat(ex.code()).isEqualTo(ReviewReadErrorCode.COMMENTS_CHANGED));
        var after = stats(null);
        assertThat(after.totalReviews()).isEqualTo(2);
        assertThat(after.subcategories().service().feedback().get(4).percent()).isEqualByComparingTo("100");
        assertThat(after.subcategories().service().feedback().get(5).percent()).isEqualByComparingTo("50");
        assertThat(after.commentsCursor()).isNull();
        Integer count = shards.read(1, db -> db.queryForObject("SELECT count(*) FROM review_archive", Integer.class));
        assertThat(count).isOne();
        assertThat(add(A, "c", 2, null, 1).reviewId()).isNotEqualTo(c.reviewId());
    }

    @Test
    void mineUsesOriginalCreationTimeAndBreaksTiesAcrossThePageBoundary() {
        List<Review> rows = new ArrayList<>();
        for (int i = 0; i < 22; i++) {
            Review saved = add(i % 2 == 0 ? A : B, "page-" + i, 5, "original", 5);
            rows.add(saved);
        }
        // The scheduled relay can own an outbox row when the immediate flush uses SKIP LOCKED.
        // Wait for the projections before changing their timestamps to exercise pagination.
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                rows.forEach(row -> assertThat(index.owned(OWNER, row.reviewId()))
                        .hasValueSatisfying(entry -> assertThat(entry.createdAt()).isEqualTo(row.createdAt()))));
        // Force opposite UUID/time orders, with a tie at positions 20 and 21.
        rows.sort(Comparator.comparing(r -> r.reviewId().toString()));
        for (int i = 0; i < rows.size(); i++) {
            Review row = rows.get(i);
            var created = java.sql.Timestamp.from(FIRST.minusSeconds(i == 20 ? 19 : i));
            shards.write(shards.route(row.providerId()).number(), db ->
                    db.update("UPDATE review SET created_at=? WHERE review_id=?", created, row.reviewId()));
            core.update("UPDATE review_locator SET created_at=? WHERE review_id=?", created, row.reviewId());
        }
        Collections.swap(rows, 19, 20);
        reviews.edit(OWNER, rows.getLast().reviewId(), new Edit(1, null, true, "changed", null));
        var first = reviews.mine(OWNER, null);
        assertThat(first.items()).hasSize(20);
        assertThat(first.nextCursor()).isNotBlank();
        var newer = add(B, "newer", 5, "new", 5);
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(index.owned(OWNER, newer.reviewId())).isPresent());
        var second = reviews.mine(OWNER, first.nextCursor());
        assertThat(second.nextCursor()).isNull();
        var received = new ArrayList<>(first.items());
        received.addAll(second.items());
        assertThat(received).extracting(Review::reviewId).containsExactlyElementsOf(
                rows.stream().map(Review::reviewId).toList());
        assertThat(received.getLast().comment()).isEqualTo("changed");
    }

    @Test
    void movesToANewerVersionOnceWhenTwoTabsEdit() throws Exception {
        var r = add(A, "edit", 5, "before", 5);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var start = new CyclicBarrier(2);
            Callable<String> update = () -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    return "version-" + reviews.edit(OWNER, r.reviewId(), new Edit(1, null, true, "after", null)).version();
                } catch (ApiException ex) {
                    return ex.code();
                }
            };
            var left = executor.submit(update);
            var right = executor.submit(update);
            assertThat(List.of(left.get(15,TimeUnit.SECONDS), right.get(15,TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("version-2", "VERSION_CONFLICT");
        }
        assertThat(stats(null).comments().getFirst().comment()).isEqualTo("after");
        assertThatThrownBy(() -> reviews.archive(UUID.randomUUID(), r.reviewId()))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("REVIEW_NOT_FOUND"));
        assertThatThrownBy(() -> reviews.create(OWNER, request(A, "edit", 1, null, 1)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("REVIEW_EXISTS"));
    }

    @Test
    void bookingLookupReadsBothShardsBeforeLocatorCatchesUp() {
        var b = add(B, "b", 1, null, 2);
        allow(A, "a");
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("core temporarily down"))
                .doCallRealMethod().when(index).apply(anyInt(), any());
        var a = reviews.create(OWNER, request(A, "a", 5, null, 1));
        assertThat(index.owned(OWNER, a.reviewId())).isEmpty();
        var keys = List.of(new BookingReviewKey(B,"b"), new BookingReviewKey(A,"a"), new BookingReviewKey(A,"missing"));
        var result = bookings.findActiveReviews(new BookingReviewQuery(OWNER, keys));
        assertThat(result).extracting(BookingReviewLookupDto::reviewId).containsExactly(b.reviewId(), a.reviewId(), null);
        assertThat(bookings.findActiveReviews(new BookingReviewQuery(UUID.randomUUID(), keys)))
                .allMatch(row -> row.reviewId() == null);
        shards.write(1, db -> db.update("UPDATE review_outbox SET available_at=now()"));
        // Exercise the scheduled retry itself with payments off, rather than calling it directly.
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(reviews.mine(OWNER, null).items()).hasSize(2));
        reviews.archive(OWNER, a.reviewId());
        index.apply(1, new ReviewIndex.Event(a.reviewId(), OWNER, A, "a",1,"ACTIVE", a.createdAt()));
        assertThat(index.owned(OWNER, a.reviewId())).isEmpty();
        assertThat(bookings.findActiveReviews(new BookingReviewQuery(OWNER, keys)).get(1).reviewId()).isNull();
        assertThatThrownBy(() -> bookings.findActiveReviews(new BookingReviewQuery(OWNER, List.of(keys.getFirst(), keys.getFirst()))))
                .isInstanceOfSatisfying(ReviewReadException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ReviewReadErrorCode.INVALID_BOOKING_REVIEW_QUERY));
    }

    @Test
    void partnerCannotOpenTomorrowByReportingAFutureCheck(@Autowired Clock clock) {
        saveBooking(A, "tomorrow");
        var zone = ZoneId.of("Asia/Ho_Chi_Minh");
        var tomorrow = LocalDate.now(clock.withZone(zone)).plusDays(1);
        core.update("""
                UPDATE booking_order SET check_in=?, check_out=? WHERE order_id IN
                    (SELECT order_id FROM booking_mirror WHERE booking_ref='tomorrow')
                """, tomorrow, tomorrow.plusDays(2));
        when(eligibility.reviewEligibility(OWNER, "tomorrow")).thenReturn(new PartnerClient.Eligibility(
                "tomorrow", OWNER, A, true, tomorrow, zone.getId(), null, tomorrow.atStartOfDay(zone).toInstant()));
        assertThatThrownBy(() -> reviews.create(OWNER, request(A, "tomorrow", 5, null, 2)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("REVIEW_ELIGIBILITY_UNAVAILABLE"));
        assertThat(stats(null).totalReviews()).isZero();
    }

    @Test
    void cannotUseAnEarlierStayOrInventAMissingDenialAsEvidence() {
        saveBooking(A, "mismatch");
        var input = request(A, "mismatch", 5, null, 2);
        var stay = LocalDate.of(2026, 12, 19);
        String zone = "Asia/Ho_Chi_Minh";
        when(eligibility.reviewEligibility(OWNER, "mismatch")).thenReturn(
                new PartnerClient.Eligibility("mismatch", OWNER, A, true, stay.minusDays(1), zone, null, FIRST),
                new PartnerClient.Eligibility("mismatch", OWNER, A, true, stay, "Australia/Sydney", null, FIRST),
                new PartnerClient.Eligibility("mismatch", OWNER, A, false, null, null, "NOT_OWNER", FIRST),
                new PartnerClient.Eligibility("mismatch", OWNER, A, false, stay, zone, "STAY_NOT_STARTED", FIRST));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> reviews.create(OWNER, input))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo("REVIEW_ELIGIBILITY_UNAVAILABLE"));
        }
        assertThat(stats(null).totalReviews()).isZero();
    }

    @Test
    void rejectsInconsistentProofAndHonoursLocalMidnight() {
        saveBooking(B, "ref");
        Create input = request(A, "ref", 5, null, 2);
        when(eligibility.reviewEligibility(OWNER, "ref")).thenReturn(null, proof(B, "ref", FIRST.minusSeconds(1)),
                proof(B, "ref", FIRST), new PartnerClient.Eligibility("ref", OWNER, B, false,
                        LocalDate.of(2026,12,19), "Asia/Ho_Chi_Minh", "NOT_OWNER", FIRST));
        for (var code : List.of("REVIEW_ELIGIBILITY_UNAVAILABLE","REVIEW_ELIGIBILITY_UNAVAILABLE",
                "VALIDATION_FAILED","REVIEW_NOT_ELIGIBLE")) {
            assertThatThrownBy(() -> reviews.create(OWNER, input))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo(code));
        }
        assertThat(stats(null).totalReviews()).isZero();
        assertThat(add(A, "first-day", 5, null, 2).version()).isOne();
    }

    @Test
    void ratingsRequireCustomerAndDoNotLeakPrivateFields() throws Exception {
        add(A,"private",4,"public",5);
        String path = "/providers/" + A + "/rating-stats";
        var session = UUID.randomUUID();
        var issued = tokens.issue(new CurrentPrincipal(OWNER,"CUSTOMER",session),1,Instant.now().plusSeconds(300));
        when(sessions.active(OWNER,session,"CUSTOMER",1)).thenReturn(true);
        String auth = "Authorization";
        String token = "Bearer " + issued.value();
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("X-Service-Auth", "test-only")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header(auth,token).param("scope","ROOM,ROOM"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.overall").hasJsonPath()).andExpect(jsonPath("$.overall").isEmpty())
                .andExpect(jsonPath("$.comments").isEmpty()).andExpect(jsonPath("$.subcategories.room.count").value(1));
        var body = mvc.perform(get(path).header(auth,token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.comments[0].comment").value("public"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("customerId", "bookingRef", "version", "shard", OWNER.toString());
        mvc.perform(get(path).header(auth,token).param("scope","ROOM,"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_SCOPE"));
        mvc.perform(get(path).header(auth,token).param("commentsLimit","0"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_COMMENTS_LIMIT"));
    }

    @Test
    void browserRequiresLiveTokenAndCsrfAndChecksInputBeforeCallingPartner() throws Exception {
        var session = UUID.randomUUID();
        var issued = tokens.issue(new CurrentPrincipal(OWNER,"CUSTOMER",session),1,Instant.now().plusSeconds(300));
        when(sessions.active(OWNER,session,"CUSTOMER",1)).thenReturn(true);
        var header = "Bearer " + issued.value();
        var cookie = mvc.perform(get("/auth/csrf").secure(true)).andReturn().getResponse().getCookie("XSRF-TOKEN");
        String payload = """
                {"providerId":"%s","bookingRef":"abc","overall":5,"comment":"abc",
                 "subcategories":{"service":{"stars":4,"feedbackOptions":["SERVICE_HIGH_1"]},
                   "friendliness":{"stars":1,"feedbackOptions":[]},"room":{"stars":2,"feedbackOptions":[]}}}
                """.formatted(A);
        String origin = "https://portal.test";
        mvc.perform(post("/reviews").header("Origin",origin).header("Authorization",header)
                .contentType("application/json").content(payload)).andExpect(status().isForbidden());
        for (String bad : List.of(payload.replace("HIGH","LOW"), payload.replace("abc\",\n", "x ".repeat(1001) + "\",\n"),
                payload.replace("\"bookingRef\":\"abc\"", "\"bookingRef\":\"bkg_7\\n\""),
                payload.replace("\"overall\":5","\"overall\":\"5\""))) {
            mvc.perform(post("/reviews").header("Origin",origin).header("Authorization",header)
                    .cookie(cookie).header("X-XSRF-TOKEN",cookie.getValue()).contentType("application/json").content(bad))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        mvc.perform(post("/reviews").header("Origin",origin).header("Authorization",header)
                .cookie(cookie).header("X-XSRF-TOKEN",cookie.getValue()).contentType("application/json"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(eligibility);
        allow(A, "abc");
        var body = mvc.perform(post("/reviews").header("Origin",origin).header("Authorization",header)
                .cookie(cookie).header("X-XSRF-TOKEN",cookie.getValue()).contentType("application/json").content(payload))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = json.readTree(body).get("reviewId").asString();
        mvc.perform(get("/providers/" + A + "/rating-stats").header("Authorization",header)).andExpect(status().isOk());
        mvc.perform(put("/reviews/" + id).header("Origin",origin).header("Authorization",header)
                .cookie(cookie).header("X-XSRF-TOKEN",cookie.getValue()).contentType("application/json")
                .content("{\"version\":1,\"comment\":null}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2)).andExpect(jsonPath("$.overall").value(5));
        mvc.perform(delete("/reviews/" + id).header("Origin",origin).header("Authorization",header)
                .cookie(cookie).header("X-XSRF-TOKEN",cookie.getValue())).andExpect(status().isNoContent());
        mvc.perform(get("/reviews/me").header("Authorization",header)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void rejectsControlsBeforeEligibilityAndPreserves64CodePoints(@Autowired ReviewWebInternalApi web) {
        String limit = "P/" + "\uD83C\uDFE8".repeat(62);
        var body = json.createObjectNode().put("providerId", A.toString()).put("overall", 5);
        body.set("subcategories", json.valueToTree(request(A, limit, 5, null, 4).change().scores()));
        for (String invalid : List.of("  ", "bkg_7\n", "ab\tcd", "ab\u007f", "ab\u0085", "a\0b", limit + "x")) {
            assertThatThrownBy(() -> web.create(OWNER, body.put("bookingRef", invalid)))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("VALIDATION_FAILED"));
        }
        verifyNoInteractions(eligibility);
        allow(A, limit);
        var saved = web.create(OWNER, body.put("bookingRef", limit));
        assertThat(saved.bookingRef()).isEqualTo(limit);
    }

    @Test
    void existingOpaqueReferencesDoNotBreakTheMyBookingsBatch() {
        var existing = add(A, "legacy-old", 5, null, 4);
        // Stored directly: a new review with such a number is refused.
        shards.write(shards.route(A).number(), db -> db.update(
                "UPDATE review SET booking_ref=? WHERE review_id=?", "legacy\n", existing.reviewId()));
        var keys = List.of(new BookingReviewKey(A, "legacy"), new BookingReviewKey(A, "legacy\n"));
        var result = bookings.findActiveReviews(new BookingReviewQuery(OWNER, keys));
        assertThat(result).extracting(BookingReviewLookupDto::reviewId).containsExactly(null, existing.reviewId());
    }

    @Test
    void rejectsInvalidBatchMembersAndTamperedContinuations() {
        assertThatThrownBy(() -> new BookingReviewQuery(OWNER, Collections.singletonList(null)))
                .isInstanceOfSatisfying(ReviewReadException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ReviewReadErrorCode.INVALID_BOOKING_REVIEW_QUERY));
        assertThat(bookings.findActiveReviews(new BookingReviewQuery(OWNER, List.of()))).isEmpty();
        add(A,"c1",5,"old",4);
        add(A,"c2",1,"new",2);
        var cursor = stats(null).commentsCursor();
        for (var invalid : List.of(new RatingStatsQuery(B,ALL,cursor,1),
                new RatingStatsQuery(A,Set.of(RatingScope.ROOM),cursor,1),
                new RatingStatsQuery(A,ALL,cursor.substring(0, cursor.length()-5),1))) {
            assertThatThrownBy(() -> ratings.getRatingStats(invalid)).isInstanceOfSatisfying(ReviewReadException.class,
                    ex -> assertThat(ex.code()).isEqualTo(ReviewReadErrorCode.INVALID_CURSOR));
        }
    }

    /** My Bookings (#127) reads the shards themselves, so a review counts at once, and an archived one no longer does. */
    @Test
    void aStayLeavesNotReviewedWithItsReviewAndComesBackWhenThatIsArchived() {
        core.update("TRUNCATE booking_order CASCADE"); // setup leaves the orders of earlier tests, and those are in Past
        allow(A, "stay-a");
        allow(B, "stay-b"); // on the other shard
        assertThat(refs(pages.myBookings(OWNER).notReviewed())).containsExactlyInAnyOrder("stay-a", "stay-b");
        assertThat(refs(pages.myBookings(OWNER).past())).isEmpty();

        var a = reviews.create(OWNER, request(A, "stay-a", 5, null, 4));
        var b = reviews.create(OWNER, request(B, "stay-b", 3, null, 4));
        assertThat(pages.myBookings(OWNER).notReviewed()).isEmpty();
        assertThat(pages.myBookings(OWNER).past())
                .extracting(BookingSummary::bookingRef, booking -> String.valueOf(booking.reviewId()))
                .containsExactlyInAnyOrder(tuple("stay-a", a.reviewId().toString()), tuple("stay-b", b.reviewId().toString()));

        reviews.archive(OWNER, a.reviewId());
        assertThat(refs(pages.myBookings(OWNER).notReviewed())).containsExactly("stay-a");
        assertThat(refs(pages.myBookings(OWNER).past())).containsExactly("stay-b");
    }

    /** Without Kafka the stub answers from our own bookings (#127 D6), so the check against them passes too. */
    @Test
    void withoutKafkaAStartedStayCanBeReviewedAndAFutureOneCannot(@Autowired SavedBookings saved,
            @Autowired Clock clock) {
        var stub = StubAnswers.from(saved, clock);
        when(eligibility.reviewEligibility(any(), any())).thenAnswer(
                call -> stub.reviewEligibility(call.getArgument(0), call.getArgument(1)));
        saveBooking(A, "stub-started");
        saveBooking(A, "stub-future");
        core.update("""
                UPDATE booking_order SET check_in = CURRENT_DATE + 30, check_out = CURRENT_DATE + 31 WHERE order_id IN
                    (SELECT order_id FROM booking_mirror WHERE booking_ref = 'stub-future')
                """);

        assertThat(reviews.create(OWNER, request(A, "stub-started", 4, null, 4)).bookingRef()).isEqualTo("stub-started");
        assertThatThrownBy(() -> reviews.create(OWNER, request(A, "stub-future", 4, null, 4)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("REVIEW_NOT_ELIGIBLE"));
        assertThatThrownBy(() -> reviews.create(OWNER, request(A, "stub-unknown", 4, null, 4)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("NOT_FOUND"));
    }

    /** What the Kafka adapter throws for an answer it can't use, like an id or a date in another form (contract 6a). */
    @Test
    void anUnusablePartnerAnswerIsReviewEligibilityUnavailable() {
        doThrow(new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "PARTNER_UNAVAILABLE", "eligible"))
                .when(eligibility).reviewEligibility(OWNER, "unusable");
        saveBooking(A, "unusable");
        assertThatThrownBy(() -> reviews.create(OWNER, request(A, "unusable", 4, null, 4)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.status().value()).isEqualTo(502);
                    assertThat(ex.code()).isEqualTo("REVIEW_ELIGIBILITY_UNAVAILABLE");
                });
        assertThat(stats(null).totalReviews()).isZero();
    }

    private static List<String> refs(List<BookingSummary> bookings) {
        return bookings.stream().map(BookingSummary::bookingRef).toList();
    }

    @Test
    void noReviewIsWrittenWhileTheBookingMirrorIsMissingOrContradictsThePartner() {
        var input = request(A, "late", 5, null, 4);
        when(eligibility.reviewEligibility(OWNER, "late")).thenReturn(proof(A, "late", FIRST));
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> reviews.create(OWNER, input)).isInstanceOfSatisfying(ApiException.class,
                    ex -> assertThat(ex.code()).isEqualTo("REVIEW_ELIGIBILITY_UNAVAILABLE"));
            assertThat(stats(null).totalReviews()).isZero();
            assertThat(reviews.mine(OWNER, null).items()).isEmpty();
            if (attempt == 0) saveBooking(B, "late");
        }
    }

    @Test
    void partnerErrorsKeepTheirStatusWithoutForwardingPrivateDetails() {
        var input = request(A, "failure", 4, null, 3);
        for (var pair : Map.of("PARTNER_TIMEOUT", 504, "NOT_FOUND", 404, "UNAUTHORIZED", 502).entrySet()) {
            doThrow(new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, pair.getKey(), "private details"))
                    .when(eligibility).reviewEligibility(OWNER, "failure");
            assertThatThrownBy(() -> reviews.create(OWNER, input)).isInstanceOfSatisfying(ApiException.class, ex -> {
                assertThat(ex.status().value()).isEqualTo(pair.getValue());
                assertThat(ex.getMessage()).doesNotContain("private details");
            });
        }
        assertThat(stats(null).totalReviews()).isZero();
    }

    @Test
    void untrustedShardVersionFailsClosedRatherThanReturningAnEmptyRating() {
        var empty = ratings.getRatingStats(new RatingStatsQuery(A, null, null, null));
        assertThat(empty.overall().count()).isZero();
        assertThat(empty.subcategories().room().feedback()).hasSize(6);
        add(A, "bad-version", 3, null, 4);
        shards.write(1, db -> db.update("UPDATE provider_review_state SET statistics_version=0 WHERE provider_id=?",
                A.toString()));
        assertThatThrownBy(() -> stats(null)).isInstanceOfSatisfying(ReviewReadException.class,
                ex -> assertThat(ex.code()).isEqualTo(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE));
    }

    @Test
    void missingRouteNeverLooksLikeAnEmptyRatingEvenWithWarmCache() {
        add(A, "active", 3, null, 3);
        assertThat(stats(null).totalReviews()).isOne();
        core.update("UPDATE review_shard SET status='READ_ONLY' WHERE shard_no=1");
        assertThat(stats(null).totalReviews()).isOne();
        assertThatThrownBy(() -> add(A, "second", 2, null, 1)).isInstanceOf(ReviewReadException.class);
        core.update("DELETE FROM review_bucket_map WHERE bucket=113");
        assertThatThrownBy(() -> stats(null)).isInstanceOfSatisfying(ReviewReadException.class,
                ex -> assertThat(ex.code()).isEqualTo(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE));
    }
}
