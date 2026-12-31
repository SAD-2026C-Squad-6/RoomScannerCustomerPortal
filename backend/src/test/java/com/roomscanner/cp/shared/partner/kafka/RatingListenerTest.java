package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.roomscanner.cp.review.api.*;
import java.util.*;
import java.util.concurrent.*;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.test.context.*;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

@Testcontainers
@ActiveProfiles({"test", "reviews"})
@SpringBootTest(classes = RatingListenerTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class RatingListenerTest {
    @Container static final ConfluentKafkaContainer BROKER = new ConfluentKafkaContainer("confluentinc/cp-kafka:8.3.3")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");
    @Container static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("cp.kafka.enabled", () -> "true");
        registry.add("cp.kafka.bootstrap-servers", BROKER::getBootstrapServers);
    }

    @BeforeAll
    static void topics() throws Exception {
        try (Admin admin = Admin.create(Map.of("bootstrap.servers", BROKER.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(PartnerTopics.CP_REQUESTS, 1, (short) 1),
                    new NewTopic(PartnerTopics.CP_RESPONSES, 1, (short) 1))).all().get(20, TimeUnit.SECONDS);
        }
    }

    @Import({KafkaLinkConfig.class, PartnerMessages.class, PartnerSender.class, RatingListener.class,
            RatingReplies.class, Partner.class})
    @ImportAutoConfiguration({KafkaAutoConfiguration.class, JacksonAutoConfiguration.class})
    @EnableConfigurationProperties(KafkaSettings.class)
    static class App {
        @Bean RatingReadApi ratings() { return mock(RatingReadApi.class); }
        @Bean JdbcTemplate core() {
            var source = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
            new ResourceDatabasePopulator(new ClassPathResource(
                    "db/migration/core/V202612251200__shared_inbox_message.sql")).execute(source);
            return new JdbcTemplate(source);
        }
    }

    static class Partner {
        final BlockingQueue<ConsumerRecord<String, String>> replies = new LinkedBlockingQueue<>();
        @KafkaListener(topics = PartnerTopics.CP_RESPONSES)
        void reply(ConsumerRecord<String, String> record) { replies.add(record); }
    }

    @Autowired PartnerSender sender;
    @Autowired Partner partner;
    @Autowired RatingReadApi ratings;
    @Autowired ObjectMapper json;
    @Autowired PartnerMessages messages;
    @Autowired RatingReplies replies;
    @Autowired JdbcTemplate core;
    static final UUID ID = UUID.randomUUID();
    static final String BATCH = """
            {"providerIds":["%s"],"scope":["OVERALL"]}
            """.formatted(ID);

    String request(String id, String data) {
        return """
                {"schemaVersion":"1.0","messageId":"%s","correlationId":"c%s","source":"sea:pp",
                 "target":"sea:cp","operation":"rating.stats.get","sentAt":"2026-12-25T00:00:00Z","data":%s}
                """.formatted(id, id, data);
    }

    String roundTrip(String key, String id, String data) throws Exception {
        sender.send(PartnerTopics.CP_REQUESTS, key, request(id, data)).get(10, TimeUnit.SECONDS);
        var reply = partner.replies.poll(20, TimeUnit.SECONDS);
        assertThat(reply).isNotNull();
        assertThat(reply.key()).isEqualTo("c" + id);
        assertThat(json.readTree(reply.value()).path("correlationId").asString()).isEqualTo(reply.key());
        return reply.value();
    }

    /** For a message whose correlation ID isn't the usual one. */
    String send(String key, String wire) throws Exception {
        sender.send(PartnerTopics.CP_REQUESTS, key, wire).get(10, TimeUnit.SECONDS);
        var reply = partner.replies.poll(20, TimeUnit.SECONDS);
        assertThat(reply).isNotNull();
        return reply.value();
    }

    @Test
    void lostReplyIsReplayedAndOnlyNewIdsReadAgain() throws Exception {
        when(ratings.getOverallRatings(List.of(ID)))
                .thenThrow(new ReviewReadException(ReviewReadErrorCode.REVIEW_READ_UNAVAILABLE))
                .thenReturn(List.of(new ProviderRatingDto(ID, new RatingSummaryDto(null, 0))));
        String first = roundTrip("c1", "1", BATCH);
        assertThat(first).contains("REVIEW_READ_UNAVAILABLE");
        assertThat(roundTrip("c1", "1", BATCH)).isEqualTo(first);
        assertThat(roundTrip("c1", "1", BATCH.replace(ID.toString(), UUID.randomUUID().toString())))
                .contains("INVALID_REQUEST");
        var fresh = roundTrip("c2", "2", BATCH);
        assertThat(fresh).contains("\"average\":null", "\"count\":0", ID.toString()).doesNotContain("comments", "shard");
        assertThat(roundTrip("c2", "2", BATCH)).isEqualTo(fresh);
        verify(ratings, times(2)).getOverallRatings(List.of(ID));
    }

    @Test
    void replaySurvivesNewStoreAndRejectsChangedCorrelationWithoutTouchingGateway() throws Exception {
        UUID provider = UUID.randomUUID();
        String key = provider.toString();
        String single = "{\"providerId\":\"" + key + "\"}";
        var query = new RatingStatsQuery(provider, null, null, null);
        when(ratings.getRatingStats(query)).thenReturn(new RatingStatsDto(provider,
                new RatingSummaryDto(null, 0), null, 0, List.of(), null));
        core.update("""
                INSERT INTO inbox_message(source_system,source_event_id,payload_hash,payload,status,processed_at)
                VALUES ('GATEWAY','rating:distinct',?,'{"source":"stripe"}','PROCESSED',now())
                """, new byte[32]);

        String original = roundTrip(key, "distinct", single);
        assertThat(original).contains(key);
        String wire = request("distinct", single);
        sender.send(PartnerTopics.CP_REQUESTS, key, wire.replace("cdistinct", "changed")).get(10, TimeUnit.SECONDS);
        var conflict = partner.replies.poll(20, TimeUnit.SECONDS);
        assertThat(conflict).isNotNull();
        assertThat(conflict.key()).isEqualTo("changed");
        assertThat(json.readTree(conflict.value()).path("correlationId").asString()).isEqualTo("changed");
        assertThat(conflict.value()).contains("INVALID_REQUEST").doesNotContain(key);

        assertThat(new RatingReplies(core).first(messages.read(wire), key, () -> {
            throw new AssertionError("A fresh store must replay the persisted wire reply");
        })).contains(original);
        assertThat(roundTrip(key, "distinct", single)).isEqualTo(original);
        verify(ratings).getRatingStats(query);
        assertThat(core.queryForObject("""
                SELECT payload->>'source' FROM inbox_message
                WHERE source_system='GATEWAY' AND source_event_id='rating:distinct'
                """, String.class)).isEqualTo("stripe");
    }

    @Test
    void validatesScopeKeyProviderAndPaging() throws Exception {
        String single = "{\"providerId\":\"" + ID + "\"}";
        assertThat(roundTrip("c3", "3", BATCH.replace("OVERALL", "ROOM"))).contains("INVALID_SCOPE");
        assertThat(roundTrip("c4", "4", BATCH.replace(ID.toString(), "0-0-0-0-1"))).contains("INVALID_PROVIDER_ID");
        assertThat(roundTrip("wrong", "5", single)).contains("INVALID_REQUEST");
        assertThat(roundTrip(ID.toString(), "6", single.replace("}", ",\"commentsLimit\":1.5}")))
                .contains("INVALID_COMMENTS_LIMIT");
        when(ratings.getRatingStats(new RatingStatsQuery(ID, null, null, null)))
                .thenReturn(new RatingStatsDto(ID, new RatingSummaryDto(null, 0), null, 0, List.of(), null));
        assertThat(roundTrip(ID.toString(), "7", single)).contains("\"comments\":[]", "\"commentsCursor\":null");
    }

    /** The envelope is fine, so PP gets an answer instead of silence, and the corrected request may keep its IDs. */
    @Test
    void aFieldThatIsThereTwiceIsRefusedAndCanBeCorrected() throws Exception {
        UUID provider = UUID.randomUUID();
        String single = "{\"providerId\":\"" + provider + "\"}";
        String twice = single.replace("{", "{\"providerId\":\"" + ID + "\",");
        String refused = roundTrip(provider.toString(), "twice", twice);
        assertThat(json.readTree(refused).at("/error/code").asString()).isEqualTo("INVALID_REQUEST");
        assertThat(json.readTree(refused).at("/error/details/0/field").asString()).isEqualTo("providerId");
        assertThat(roundTrip(provider.toString(), "twice", twice)).isEqualTo(refused);

        var query = new RatingStatsQuery(provider, null, null, null);
        when(ratings.getRatingStats(query)).thenReturn(new RatingStatsDto(provider,
                new RatingSummaryDto(null, 0), null, 0, List.of(), null));
        String corrected = roundTrip(provider.toString(), "twice", single);
        assertThat(corrected).contains("\"ok\":true");
        // Each of the two keeps its own answer, whichever PP sends again.
        assertThat(roundTrip(provider.toString(), "twice", twice)).isEqualTo(refused);
        assertThat(roundTrip(provider.toString(), "twice", single)).isEqualTo(corrected);
        verify(ratings).getRatingStats(query);
    }

    /** A resend by hand can have a new sentAt. Another field that is there twice is another mistake, so it is named. */
    @Test
    void aRefusalIsSavedForTheFieldThatIsThereTwice() throws Exception {
        UUID provider = UUID.randomUUID();
        String key = provider.toString();
        String twice = "{\"providerId\":\"" + key + "\",\"providerId\":\"" + key + "\"}";
        String refused = roundTrip(key, "named", twice);
        sender.send(PartnerTopics.CP_REQUESTS, key,
                request("named", twice).replace("2026-12-25T00:00:00Z", "2026-12-25T00:01:00Z")).get(10, TimeUnit.SECONDS);
        var later = partner.replies.poll(20, TimeUnit.SECONDS);
        assertThat(later).isNotNull();
        assertThat(later.value()).isEqualTo(refused);

        String other = roundTrip(key, "named", "{\"providerId\":\"" + key + "\",\"scope\":null,\"scope\":null}");
        assertThat(json.readTree(other).at("/error/code").asString()).isEqualTo("INVALID_REQUEST");
        assertThat(json.readTree(other).at("/error/details/0/field").asString()).isEqualTo("scope");
        verify(ratings, never()).getRatingStats(new RatingStatsQuery(provider, null, null, null));
    }

    /** The correction may keep the message ID, but then with the same correlation ID and key, like every resend. */
    @Test
    void aCorrectionWithAnotherCorrelationIsRefusedAndTheRealOneStillCounts() throws Exception {
        UUID provider = UUID.randomUUID();
        String key = provider.toString();
        String single = "{\"providerId\":\"" + key + "\"}";
        String twice = single.replace("{", "{\"providerId\":\"" + ID + "\",");
        var query = new RatingStatsQuery(provider, null, null, null);
        when(ratings.getRatingStats(query)).thenReturn(new RatingStatsDto(provider,
                new RatingSummaryDto(null, 0), null, 0, List.of(), null));
        String refused = roundTrip(key, "moved", twice);

        String moved = send(key, request("moved", single).replace("cmoved", "another"));
        assertThat(json.readTree(moved).at("/error/code").asString()).isEqualTo("INVALID_REQUEST");
        assertThat(json.readTree(moved).path("correlationId").asString()).isEqualTo("another");
        verify(ratings, never()).getRatingStats(query);

        String corrected = roundTrip(key, "moved", single);
        assertThat(corrected).contains("\"ok\":true");
        assertThat(roundTrip(key, "moved", twice)).isEqualTo(refused);
        assertThat(roundTrip(key, "moved", single)).isEqualTo(corrected);
        verify(ratings).getRatingStats(query);
    }

    @Test
    void aCorrectionWithAnotherKeyIsRefusedAndTheRealOneStillCounts() throws Exception {
        UUID provider = UUID.randomUUID();
        String batch = BATCH.replace(ID.toString(), provider.toString());
        String twice = batch.replace("}", ",\"scope\":[\"OVERALL\"]}");
        when(ratings.getOverallRatings(List.of(provider))).thenReturn(List.of(new ProviderRatingDto(provider,
                new RatingSummaryDto(null, 0))));
        String refused = roundTrip("crouted", "routed", twice);
        assertThat(json.readTree(refused).at("/error/details/0/field").asString()).isEqualTo("scope");

        assertThat(roundTrip("another-key", "routed", batch)).contains("INVALID_REQUEST");
        verify(ratings, never()).getOverallRatings(List.of(provider));

        String corrected = roundTrip("crouted", "routed", batch);
        assertThat(corrected).contains("\"ok\":true");
        assertThat(roundTrip("crouted", "routed", twice)).isEqualTo(refused);
        assertThat(roundTrip("crouted", "routed", batch)).isEqualTo(corrected);
        verify(ratings).getOverallRatings(List.of(provider));
    }

    /** The other way round: a broken message with another key must not take the ID from a request we have answered. */
    @Test
    void aBrokenRequestWithAnotherKeyDoesNotTakeTheIdOfAnAnsweredOne() throws Exception {
        UUID provider = UUID.randomUUID();
        String batch = BATCH.replace(ID.toString(), provider.toString());
        String twice = batch.replace("}", ",\"scope\":[\"OVERALL\"]}");
        when(ratings.getOverallRatings(List.of(provider))).thenReturn(List.of(new ProviderRatingDto(provider,
                new RatingSummaryDto(null, 0))));
        String answered = roundTrip("ctaken", "taken", batch);

        assertThat(roundTrip("another-key", "taken", twice)).contains("INVALID_REQUEST");
        assertThat(roundTrip("another-key", "taken", batch)).contains("INVALID_REQUEST");

        assertThat(roundTrip("ctaken", "taken", batch)).isEqualTo(answered);
        String refused = roundTrip("ctaken", "taken", twice);
        assertThat(json.readTree(refused).at("/error/details/0/field").asString()).isEqualTo("scope");
        assertThat(roundTrip("ctaken", "taken", twice)).isEqualTo(refused);
        verify(ratings).getOverallRatings(List.of(provider));
    }

    /** A reply saved before #127 has no row for its IDs. It still counts, whatever comes first after the update (Minh, 30 Dec). */
    @ParameterizedTest
    @CsvSource({"another, cold, false", "cold, another-key, false", "another, cold, true", "cold, another-key, true"})
    void aReplyFromBeforeTheUpdateStaysTheAnswer(String correlation, String key, boolean isTwice) throws Exception {
        UUID provider = UUID.randomUUID();
        String batch = BATCH.replace(ID.toString(), provider.toString());
        when(ratings.getOverallRatings(List.of(provider))).thenReturn(List.of(new ProviderRatingDto(provider,
                new RatingSummaryDto(null, 0))));
        core.update("DELETE FROM inbox_message WHERE source_event_id LIKE 'rating%:old'");
        String saved = roundTrip("cold", "old", batch);
        assertThat(core.update("DELETE FROM inbox_message WHERE source_event_id = 'rating-ids:old'")).isOne();

        String wrong = request("old", isTwice ? batch.replace("}", ",\"scope\":[\"OVERALL\"]}") : batch);
        assertThat(send(key, wrong.replace("\"cold\"", "\"" + correlation + "\""))).contains("INVALID_REQUEST");

        assertThat(roundTrip("cold", "old", batch)).isEqualTo(saved);
        verify(ratings).getOverallRatings(List.of(provider));
    }

    /** The field's name is in the reply we save, and PostgreSQL can't save a zero character. */
    @Test
    void aRefusalIsSavedWhateverTheNameOfTheField() throws Exception {
        int id = 0;
        for (String name : List.of("zero\\u0000", "x".repeat(5000))) {
            String twice = "{\"" + name + "\":1,\"" + name + "\":1}";
            String refused = roundTrip(ID.toString(), "name" + ++id, twice);
            assertThat(refused).contains("INVALID_REQUEST");
            assertThat(roundTrip(ID.toString(), "name" + id, twice)).isEqualTo(refused);
        }
    }

    @Test
    void aMissingKeyIsAStableFailureEvenIfTheSenderChangesItLater() throws Exception {
        String invalid = roundTrip(null, "9", BATCH);
        assertThat(invalid).contains("INVALID_REQUEST");
        assertThat(roundTrip(null, "9", BATCH)).isEqualTo(invalid);
        assertThat(roundTrip("c9", "9", BATCH)).contains("INVALID_REQUEST");
    }

    @Test
    void failedPublishKeepsTheExactWinnerForPartnerRetry() {
        var outgoing = mock(PartnerSender.class);
        var calls = mock(RatingReadApi.class);
        when(calls.getOverallRatings(List.of(ID))).thenReturn(List.of(new ProviderRatingDto(ID, new RatingSummaryDto(null, 0))));
        when(outgoing.send(eq(PartnerTopics.CP_RESPONSES), eq("c10"), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new TimeoutException()))
                .thenReturn(CompletableFuture.completedFuture(null));
        var listener = new RatingListener(messages, outgoing, calls, replies);
        var record = new ConsumerRecord<>(PartnerTopics.CP_REQUESTS, 0, 1, "c10", request("10", BATCH));
        listener.receive(record);
        listener.receive(record);
        var wire = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(outgoing, times(2)).send(eq(PartnerTopics.CP_RESPONSES), eq("c10"), wire.capture());
        assertThat(wire.getAllValues().getFirst()).isEqualTo(wire.getAllValues().getLast());
        verify(calls).getOverallRatings(List.of(ID));
    }

    @Test
    void unavailableReplayStoreCannotLeakUncommittedResults() {
        var db = mock(JdbcTemplate.class);
        when(db.query(anyString(), org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Object>>any(),
                anyString())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("offline"));
        var outgoing = mock(PartnerSender.class);
        var calls = mock(RatingReadApi.class);
        var listener = new RatingListener(messages, outgoing, calls, new RatingReplies(db));
        var record = new ConsumerRecord<>(PartnerTopics.CP_REQUESTS, 0, 1, "c11", request("11", BATCH));
        assertThatThrownBy(() -> listener.receive(record))
                .isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);
        verifyNoInteractions(calls, outgoing);
    }

    @Test
    void concurrentReplicasPublishOnlyTheWinner() throws Exception {
        var barrier = new CyclicBarrier(2);
        var message = messages.read(request("8", BATCH));
        try (var workers = Executors.newFixedThreadPool(2)) {
            Callable<String> read = () -> replies.first(message, "c8", () -> {
                try { barrier.await(5, TimeUnit.SECONDS); }
                catch (Exception e) { throw new AssertionError(e); }
                return UUID.randomUUID().toString();
            }).orElseThrow();
            var a = workers.submit(read);
            var b = workers.submit(read);
            assertThat(a.get(10, TimeUnit.SECONDS)).isEqualTo(b.get(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void explicitNullsAreOmissionsEvenOnReplay() throws Exception {
        UUID provider = UUID.randomUUID();
        String key = provider.toString();
        var query = new RatingStatsQuery(provider, null, null, null);
        when(ratings.getRatingStats(query)).thenReturn(new RatingStatsDto(provider,
                new RatingSummaryDto(null, 0), null, 0, List.of(), null));
        String single = "{\"providerId\":\"" + key + "\"}";
        String explicit = single.replace("}", """
                ,"providerIds":null,"scope":null,"commentsCursor":null,"commentsLimit":null}""");
        String first = roundTrip(key, "null-fields", explicit);
        assertThat(first).contains("\"ok\":true", "\"commentsCursor\":null");
        assertThat(roundTrip(key, "null-fields", single)).isEqualTo(first);
        verify(ratings).getRatingStats(query);
    }

    @Test
    void errorNullGetsAReply() throws Exception {
        UUID provider = UUID.randomUUID();
        String batch = BATCH.replace(ID.toString(), provider.toString());
        when(ratings.getOverallRatings(List.of(provider))).thenReturn(List.of(new ProviderRatingDto(provider,
                new RatingSummaryDto(null, 0))));
        String id = "null-error";
        String wire = request(id, batch).replace("\"data\":", "\"error\":null,\"data\":");
        sender.send(PartnerTopics.CP_REQUESTS, "c" + id, wire).get(10, TimeUnit.SECONDS);
        var reply = partner.replies.poll(15, TimeUnit.SECONDS);
        assertThat(reply).isNotNull();
        assertThat(reply.key()).isEqualTo("c" + id);
        assertThat(reply.value()).contains("\"ok\":true");
    }

    @Test
    void aDifferentBatchKeyIsAdvisoryButCannotChangeOnReplay() throws Exception {
        UUID provider = UUID.randomUUID();
        String batch = BATCH.replace(ID.toString(), provider.toString());
        when(ratings.getOverallRatings(List.of(provider))).thenReturn(List.of(new ProviderRatingDto(provider,
                new RatingSummaryDto(null, 0))));
        String data = batch.replace("}", ",\"providerId\":null,\"commentsLimit\":null,\"commentsCursor\":null}");
        String original = roundTrip("other-batch-key", "batch", data);
        assertThat(original).contains("\"ok\":true");
        assertThat(roundTrip("other-batch-key", "batch", batch)).isEqualTo(original);
        assertThat(roundTrip("cbatch", "batch", batch)).contains("INVALID_REQUEST");
        assertThat(roundTrip("cbad", "bad", data.replace("\"commentsLimit\":null", "\"commentsLimit\":1")))
                .contains("INVALID_REQUEST");
        assertThat(roundTrip("cno", "no", "{\"providerId\":null,\"providerIds\":null}")).contains("INVALID_REQUEST");
        assertThat(roundTrip("cempty", "empty", BATCH.replace("[\"OVERALL\"]", "null"))).contains("INVALID_SCOPE");
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void droppedRequestsLogOnlyTheirLocationAndReason(org.springframework.boot.test.system.CapturedOutput output) {
        var outgoing = mock(PartnerSender.class);
        var calls = mock(RatingReadApi.class);
        var listener = new RatingListener(messages, outgoing, calls, replies);
        for (String wire : List.of("{private-payload", request("private-id", BATCH)
                .replace("rating.stats.get", "private-operation"), request("private-id", BATCH)
                .replace("2026-12-25T00:00:00Z", "private-time"))) {
            listener.receive(new ConsumerRecord<>(PartnerTopics.CP_REQUESTS, 2, 42, "private-key", wire));
        }
        verifyNoInteractions(calls, outgoing);
        assertThat(output.getAll()).contains("partition 2 offset 42", "Expected a rating request", "sentAt")
                .doesNotContain("private-payload", "private-id", "private-operation", "private-time", "private-key");
    }
}
