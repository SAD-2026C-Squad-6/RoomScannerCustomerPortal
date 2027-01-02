package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventFavoritedSender;
import com.roomscanner.cp.eventnotification.api.EventStatus;
import com.roomscanner.cp.eventnotification.api.EventSuggestionNotice;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import com.roomscanner.cp.shared.dto.ProviderType;
import com.roomscanner.cp.shared.dto.RoomType;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.security.SeedBrowser;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * event.favorited → event.notification over a real broker, with a small pretend Provider Portal (#132, contract 5c).
 * Events and Notifications are their own modules: here they only say "still notifiable" and record what they got.
 */
@Testcontainers
@SpringBootTest(properties = {"cp.kafka.enabled=true", "cp.partner.client=kafka", "cp.payment.timers=false",
        "cp.events.reminders=false", "cp.search.city-fetch=false"})
@ActiveProfiles("dev")
@Import({TestcontainersConfiguration.class, KafkaEventTest.PretendPp.class})
class KafkaEventTest {

    @Container
    static final ConfluentKafkaContainer BROKER = new ConfluentKafkaContainer("confluentinc/cp-kafka:8.3.3")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false")
            .withStartupAttempts(2);

    @DynamicPropertySource
    static void servers(DynamicPropertyRegistry registry) {
        registry.add("cp.kafka.bootstrap-servers", BROKER::getBootstrapServers);
        SeedBrowser.useTestRedis(registry);
    }

    /** Team 11 creates pp.requests; CP creates cp.events itself. */
    @BeforeAll
    static void team11CreatesItsTopics() throws Exception {
        try (Admin admin = Admin.create(Map.of("bootstrap.servers", BROKER.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(PartnerTopics.PP_REQUESTS, 1, (short) 1),
                    new NewTopic(PartnerTopics.PP_RESPONSES, 1, (short) 1))).all().get(20, TimeUnit.SECONDS);
        }
    }

    /** Reads pp.requests and answers event.favorited on cp.events, like Team 11. */
    @TestConfiguration
    static class PretendPp {
        final List<ConsumerRecord<String, String>> received = new CopyOnWriteArrayList<>();
        volatile Function<JsonNode, String> answer = request -> null;
        @Autowired KafkaTemplate<Object, Object> kafka;
        @Autowired ObjectMapper json;

        @KafkaListener(topics = PartnerTopics.PP_REQUESTS, groupId = "pretend-pp-events")
        void on(ConsumerRecord<String, String> message) {
            received.add(message);
            JsonNode request = json.readTree(message.value());
            String outcome = answer.apply(request);
            if (outcome != null) {
                reply(request.path("correlationId").asString(), outcome);
            }
        }

        void reply(String correlationId, String outcome) {
            kafka.send(PartnerTopics.CP_EVENTS, "event", """
                    {"schemaVersion":"1.0","messageId":"%s","correlationId":"%s","operation":"event.notification",
                     "source":"sea:pp","target":"sea:cp","sentAt":"2027-02-10T17:00:02Z",%s}"""
                    .formatted(UUID.randomUUID(), correlationId, outcome));
        }
    }

    private static final String TWO_HOTELS = """
            "ok":true,"error":null,"data":{"eventId":"e","cityId":"VN-VTR","event":{},"providers":[
              {"providerId":"85ee2be6-6f09-5676-ad45-b7e7c1f85428","name":"Muong Thanh Hotel",
               "logoUrl":"https://cdn.example/muong.png","type":"HOTEL","overallRating":4.7,
               "pricePerNight":{"amount":4600,"currency":"USD"},"roomName":"Deluxe Twin","roomType":"SINGLE_TWIN"},
              {"providerId":"0ee03124-f0c4-5858-a254-775885da0d66","name":"Viet Tri Riverside Hotel",
               "logoUrl":"https://cdn.example/vtr.png","type":"HOTEL","overallRating":null,
               "pricePerNight":{"amount":3700,"currency":"USD"},"roomName":"Standard Double","roomType":"DOUBLE"}]}""";

    @Autowired EventFavoritedSender sender;
    @Autowired PretendPp pp;
    @Autowired JdbcClient jdbc;
    @Autowired ObjectMapper json;
    @MockitoSpyBean EventApi events;
    @MockitoSpyBean NotificationApi notifications;

    private final UUID favorite = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private final UUID event = UUID.randomUUID();
    private final Instant startsAt = Instant.parse("2027-04-11T17:00:00Z");
    private final Instant endsAt = Instant.parse("2027-04-14T17:00:00Z");

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM kafka_request").update();
        pp.received.clear();
        pp.answer = request -> null;
        clearInvocations(notifications);
        doReturn(Optional.of(new NotifiableFavorite(favorite, customer, event, 3, "Hùng King's Temple Festival",
                "VN-VTR", "Hùng Temple, Phú Thọ", startsAt))).when(events).findNotifiable(any(), any());
        doNothing().when(notifications).notifyEventSuggestion(any());
    }

    @Test
    void theRequestFollowsTheContractAndTheAnswerBecomesANotice() {
        pp.answer = request -> TWO_HOTELS;

        sender.send(due(3));

        ConsumerRecord<String, String> sent = await().atMost(Duration.ofSeconds(15))
                .until(() -> pp.received.isEmpty() ? null : pp.received.getFirst(), it -> it != null);
        assertThat(sent.key()).as("key eventId, contract 5c").isEqualTo(event.toString());
        JsonNode message = json.readTree(sent.value());
        assertThat(message.path("operation").asString()).isEqualTo("event.favorited");
        JsonNode data = message.path("data");
        assertThat(data.path("eventId").asString()).isEqualTo(event.toString());
        assertThat(data.path("cityId").asString()).isEqualTo("VN-VTR");
        assertThat(data.path("customerId").asString()).isEqualTo(customer.toString());
        assertThat(data.path("event").path("name").asString()).isEqualTo("Hùng King's Temple Festival");
        assertThat(data.path("event").path("location").asString()).isEqualTo("Hùng Temple, Phú Thọ");
        assertThat(Instant.parse(data.path("event").path("startsAt").asString())).isEqualTo(startsAt);
        assertThat(Instant.parse(data.path("event").path("endsAt").asString())).isEqualTo(endsAt);

        ArgumentCaptor<EventSuggestionNotice> notice = ArgumentCaptor.forClass(EventSuggestionNotice.class);
        verify(notifications, timeout(15_000)).notifyEventSuggestion(notice.capture());
        assertThat(notice.getValue().favoriteId()).as("from our own request").isEqualTo(favorite);
        assertThat(notice.getValue().eventVersion()).isEqualTo(3);
        assertThat(notice.getValue().providers()).extracting("name")
                .containsExactly("Muong Thanh Hotel", "Viet Tri Riverside Hotel");
        assertThat(notice.getValue().providers().getFirst().type()).isEqualTo(ProviderType.HOTEL);
        assertThat(notice.getValue().providers().getFirst().overallRating()).isEqualByComparingTo(new BigDecimal("4.7"));
        assertThat(notice.getValue().providers().getFirst().pricePerNight()).isEqualTo(new Money(4600, "USD"));
        assertThat(notice.getValue().providers().get(1).overallRating()).as("no ratings yet").isNull();
        assertThat(notice.getValue().providers().get(1).roomType()).isEqualTo(RoomType.DOUBLE);
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status()));
    }

    /** No answer: sent again with the same messageId, so PP repeats its notice instead of making a second one. */
    @Test
    void anUnansweredRequestIsSentAgainUnchanged() {
        sender.send(due(3));

        await().atMost(Duration.ofSeconds(20)).until(() -> pp.received.size() >= 2);
        assertThat(pp.received.get(1).value()).isEqualTo(pp.received.get(0).value());
        assertThat(pp.received.get(1).key()).isEqualTo(event.toString());

        pp.answer = request -> TWO_HOTELS;
        verify(notifications, timeout(20_000)).notifyEventSuggestion(any());
    }

    /** A repeated answer is passed on again; Notifications keeps one notice per favourite and version. */
    @Test
    void aRepeatedAnswerStillNamesTheSameFavourite() {
        pp.answer = request -> TWO_HOTELS;
        sender.send(due(3));
        verify(notifications, timeout(15_000)).notifyEventSuggestion(any());
        String correlationId = json.readTree(pp.received.getFirst().value()).path("correlationId").asString();

        pp.reply(correlationId, TWO_HOTELS);

        ArgumentCaptor<EventSuggestionNotice> notices = ArgumentCaptor.forClass(EventSuggestionNotice.class);
        verify(notifications, timeout(15_000).times(2)).notifyEventSuggestion(notices.capture());
        assertThat(notices.getAllValues()).extracting(EventSuggestionNotice::favoriteId).containsOnly(favorite);
    }

    @Test
    void aRefusalOrAnAnswerThatIsNotOursMakesNoNotice() {
        pp.answer = request -> """
                "ok":false,"data":null,"error":{"code":"INVALID_REQUEST","message":"Unknown city","details":[]}""";
        sender.send(due(3));
        await().atMost(Duration.ofSeconds(15)).until(() -> "REPLIED".equals(status()));

        pp.reply(UUID.randomUUID().toString(), TWO_HOTELS);
        pp.reply("not-a-uuid", TWO_HOTELS);
        verify(notifications, after(3_000).never()).notifyEventSuggestion(any());
    }

    /** INTERNAL is a fault on PP's side, not an answer: the same request goes out again, and the notice still comes. */
    @Test
    void aFaultOnTeam11sSideIsNotAnAnswerSoTheRequestIsSentAgain() {
        pp.answer = request -> pp.received.size() == 1 ? """
                "ok":false,"data":null,"error":{"code":"INTERNAL","message":"Try again later.","details":[]}""" : TWO_HOTELS;

        sender.send(due(3));

        verify(notifications, timeout(20_000)).notifyEventSuggestion(any());
        assertThat(pp.received).hasSize(2);
        assertThat(pp.received.get(1).value()).isEqualTo(pp.received.get(0).value());
    }

    /** A suggestion that can't be read is skipped; the notice still goes out (also with no providers). */
    @Test
    void anUnreadableSuggestionIsSkipped() {
        pp.answer = request -> TWO_HOTELS.replace("\"type\":\"HOTEL\",\"overallRating\":4.7", "\"type\":\"CASTLE\"");
        sender.send(due(3));

        ArgumentCaptor<EventSuggestionNotice> notice = ArgumentCaptor.forClass(EventSuggestionNotice.class);
        verify(notifications, timeout(15_000)).notifyEventSuggestion(notice.capture());
        assertThat(notice.getValue().providers()).extracting("name").containsExactly("Viet Tri Riverside Hotel");
    }

    /** PostgreSQL can't save a zero character: without this check the whole notice would be lost. */
    @Test
    void aSuggestionWithAZeroCharacterIsSkipped() {
        pp.answer = request -> TWO_HOTELS.replace("Muong Thanh Hotel", "Muong\\u0000Thanh Hotel");
        sender.send(due(3));

        ArgumentCaptor<EventSuggestionNotice> notice = ArgumentCaptor.forClass(EventSuggestionNotice.class);
        verify(notifications, timeout(15_000)).notifyEventSuggestion(notice.capture());
        assertThat(notice.getValue().providers()).extracting("name").containsExactly("Viet Tri Riverside Hotel");
    }

    private DueFavorite due(long version) {
        return new DueFavorite(favorite, customer, event, "VN-VTR", startsAt, endsAt, EventStatus.PUBLISHED, version,
                version);
    }

    private String status() {
        return jdbc.sql("SELECT status FROM kafka_request WHERE operation = 'event.favorited'").query(String.class)
                .optional().orElse(null);
    }
}
