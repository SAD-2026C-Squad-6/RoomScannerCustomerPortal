package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.search.dto.CityResponse;
import com.roomscanner.cp.search.service.SearchInternalApi;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** The app starts, asks PP for its cities over a real broker, and shows the new one. Nobody has to call anything. */
@Testcontainers
@SpringBootTest(properties = {"cp.kafka.enabled=true", "cp.partner.client=kafka"})
@Import({TestcontainersConfiguration.class, KafkaCityListTest.PretendPp.class})
class KafkaCityListTest {

    @Container
    static final ConfluentKafkaContainer BROKER = new ConfluentKafkaContainer("confluentinc/cp-kafka:8.3.3")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false")
            .withStartupAttempts(2);   // Testcontainers can start its script too early ("Text file busy")

    @DynamicPropertySource
    static void broker(DynamicPropertyRegistry registry) {
        registry.add("cp.kafka.bootstrap-servers", BROKER::getBootstrapServers);
    }

    @BeforeAll
    static void team11CreatesItsTopics() throws Exception {
        try (Admin admin = Admin.create(Map.of("bootstrap.servers", BROKER.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(PartnerTopics.PP_REQUESTS, 1, (short) 1),
                    new NewTopic(PartnerTopics.PP_RESPONSES, 1, (short) 1))).all().get(20, TimeUnit.SECONDS);
        }
    }

    /** Knows one city more than our migrations. */
    static class PretendPp {
        final List<String> asked = new CopyOnWriteArrayList<>();
        @Autowired KafkaTemplate<Object, Object> kafka;
        @Autowired ObjectMapper json;

        @KafkaListener(topics = PartnerTopics.PP_REQUESTS, groupId = "pretend-pp")
        void on(String message) {
            JsonNode request = json.readTree(message);
            asked.add(request.path("operation").asString());
            kafka.send(PartnerTopics.PP_RESPONSES, "k", """
                    {"schemaVersion":"1.0","messageId":"%s","correlationId":"%s","operation":"catalogue.cities.list",
                     "source":"sea:pp","target":"sea:cp","sentAt":"2027-01-10T09:00:01Z","ok":true,"error":null,
                     "data":{"cities":[{"cityId":"VN-VCA","name":"Can Tho","countryCode":"VN",
                                        "timeZone":"Asia/Ho_Chi_Minh"}]}}"""
                    .formatted(UUID.randomUUID(), request.path("correlationId").asString()));
        }
    }

    @Autowired SearchInternalApi search;
    @Autowired PretendPp pp;

    @Test
    void theCityListIsFetchedOnceAtTheStart() {
        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> assertThat(search.listCities().cities()).hasSize(21)
                .contains(new CityResponse("VN-VCA", "Can Tho", "VN", "Asia/Ho_Chi_Minh")));

        assertThat(pp.asked).containsExactly("catalogue.cities.list");
    }
}
