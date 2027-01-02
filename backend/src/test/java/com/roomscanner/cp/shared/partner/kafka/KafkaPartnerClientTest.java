package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.service.OrderInternalApi;
import com.roomscanner.cp.search.service.SearchService;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.City;
import com.roomscanner.cp.shared.partner.PartnerClient.DiscountPolicy;
import com.roomscanner.cp.shared.partner.PartnerClient.Eligibility;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.QuoteRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.sql.DataSource;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** The whole app with Kafka switched on, asking a small pretend Provider Portal over a real broker. */
@Testcontainers
@SpringBootTest(properties = {"cp.kafka.enabled=true", "cp.partner.client=kafka", "cp.search.city-fetch=false"})
@Import({TestcontainersConfiguration.class, KafkaPartnerClientTest.PretendPp.class})
class KafkaPartnerClientTest {

    private static final SearchQuery QUERY = new SearchQuery("VN-HCM", null, List.of("HOTEL"), List.of(), List.of(),
            LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 18), null, 20);
    private static final UUID CUSTOMER = UUID.fromString("457dc4b2-c157-57ca-8516-15ec868bbb99");
    private static final String NO_CITIES = "\"ok\":true,\"data\":{\"cities\":[]},\"error\":null";
    private static final String WITHOUT_OK = "\"data\":{\"cities\":[]},\"error\":null";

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
        try (Admin admin = Admin.create(java.util.Map.of("bootstrap.servers", BROKER.getBootstrapServers()))) {
            admin.createTopics(List.of(PartnerTopics.PP_REQUESTS, PartnerTopics.PP_RESPONSES,
                            PartnerTopics.BOOKING_OUTCOME, PartnerTopics.PAYOUT_STATUS).stream()
                    .map(name -> new NewTopic(name, 1, (short) 1)).toList()).all().get(20, TimeUnit.SECONDS);
        }
    }

    /** Remembers every request and answers with what the test chose; null means it stays silent. */
    static class PretendPp {
        final List<ConsumerRecord<String, String>> received = new CopyOnWriteArrayList<>();
        volatile Function<JsonNode, String> answer;
        @Autowired KafkaTemplate<Object, Object> kafka;
        @Autowired ObjectMapper json;

        @KafkaListener(topics = PartnerTopics.PP_REQUESTS, groupId = "pretend-pp")
        void on(ConsumerRecord<String, String> message) {
            received.add(message);
            JsonNode request = json.readTree(message.value());
            String outcome = answer.apply(request);
            if (outcome != null) {
                reply(request.path("correlationId").asString(), request.path("operation").asString(), outcome);
            }
        }

        void reply(String correlationId, String operation, String outcome) {
            raw("""
                    {"schemaVersion":"1.0","messageId":"%s","correlationId":"%s","operation":"%s","source":"sea:pp",
                     "target":"sea:cp","sentAt":"2027-01-10T09:00:01Z",%s}"""
                    .formatted(UUID.randomUUID(), correlationId, operation, outcome));
        }

        void raw(String text) {
            kafka.send(PartnerTopics.PP_RESPONSES, "k", text);
        }
    }

    @Autowired PartnerClient partner;
    @Autowired SearchService search;
    @Autowired OrderInternalApi orders;
    @Autowired PretendPp pp;
    @Autowired JdbcClient jdbc;
    @Autowired DataSource database;
    @Autowired PlatformTransactionManager transactions;
    @Autowired ObjectMapper json;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM kafka_request").update();
        pp.received.clear();
        pp.answer = request -> null;
    }

    @Test
    void citiesGoToTeam11AndBack() {
        pp.answer = request -> ok("""
                {"cities":[{"cityId":"VN-HCM","name":"Ho Chi Minh City","countryCode":"VN",
                            "timeZone":"Asia/Ho_Chi_Minh","somethingNew":1}]}""");

        assertThat(partner.cities())
                .containsExactly(new City("VN-HCM", "Ho Chi Minh City", "VN", "Asia/Ho_Chi_Minh"));

        ConsumerRecord<String, String> sent = pp.received.getFirst();
        JsonNode request = json.readTree(sent.value());
        assertThat(request.path("operation").asString()).isEqualTo("catalogue.cities.list");
        assertThat(request.path("data")).isEqualTo(json.readTree("{}"));
        assertThat(sent.key()).isEqualTo(request.path("correlationId").asString());
        assertThat(request.path("messageId").asString()).isNotEqualTo(sent.key());
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status()));
    }

    @Test
    void searchSendsTheAgreedFieldsAndReadsTheProviders() {
        pp.answer = request -> ok("""
                {"providers":[{"providerId":"p1","name":"Saigon Garden","logoUrl":"https://x/l.png","type":"HOTEL",
                  "overallRating":null,"amenities":["FREE_WIFI"],"roomTypes":["DOUBLE"],
                  "roomSummaries":[{"roomId":"r1","roomType":"DOUBLE","quantityAvailable":3,
                                    "pricePerNight":{"amount":7000,"currency":"USD"}}]}],"nextCursor":"next"}""");

        SearchResult result = partner.search(QUERY);

        assertThat(sentData()).isEqualTo(json.readTree("""
                {"cityId":"VN-HCM","keyword":null,"providerTypes":["HOTEL"],"roomTypes":[],"amenities":[],
                 "checkIn":"2027-01-15","checkOut":"2027-01-18","cursor":null,"pageSize":20}"""));
        assertThat(result.nextCursor()).isEqualTo("next");
        assertThat(result.providers().getFirst().overallRating()).isNull();
        assertThat(result.providers().getFirst().roomSummaries().getFirst().pricePerNight())
                .isEqualTo(new Money(7000, "USD"));
    }

    @Test
    void roomsSendTheProviderIdWithTheSearchFields() {
        pp.answer = request -> ok("""
                {"rooms":[{"roomId":"r1","branchId":"b1","name":"Deluxe Twin","quantityAvailable":3,
                  "pricePerNight":{"amount":7000,"currency":"USD"},"images":[],"amenities":["KITCHEN"],
                  "premiumDiscount":{"packageId":"d1","name":"Spring 10%","type":"PERCENT","value":10,
                                     "currency":null,"effectiveUntil":"2027-06-30"}}],"nextCursor":null}""");

        RoomList rooms = partner.providerRooms("p1", QUERY);

        assertThat(sentData()).isEqualTo(json.readTree("""
                {"providerId":"p1","cityId":"VN-HCM","keyword":null,"providerTypes":["HOTEL"],"roomTypes":[],
                 "amenities":[],"checkIn":"2027-01-15","checkOut":"2027-01-18","cursor":null,"pageSize":20}"""));
        assertThat(rooms.rooms().getFirst().premiumDiscount().effectiveUntil()).isEqualTo("2027-06-30");
    }

    @Test
    void aQuoteComesBackWithItsPriceAndRoomsLeft() {
        pp.answer = request -> ok("""
                {"quoteId":"q1","roomId":"r1","providerId":"p1","providerName":"Saigon Garden","roomName":"Twin",
                 "roomType":"SINGLE_TWIN","images":["https://x/r.jpg"],"timeZone":"Asia/Ho_Chi_Minh",
                 "nights":2,"quantityAvailable":3,
                 "price":{"subtotal":{"amount":14000,"currency":"USD"},"discount":{"amount":1400,"currency":"USD"},
                          "total":{"amount":12600,"currency":"USD"}},
                 "discountPolicy":{"packageId":"d1","version":1},"expiresAt":"2027-03-05T04:05:00Z"}""");

        Quote quote = partner.quote(new QuoteRequest(CUSTOMER, Tier.PREMIUM, "p1", "r1", 1, 2, 0,
                LocalDate.of(2027, 4, 12), LocalDate.of(2027, 4, 14)));

        assertThat(sentData()).isEqualTo(json.readTree("""
                {"customerId":"457dc4b2-c157-57ca-8516-15ec868bbb99","membershipTier":"PREMIUM","providerId":"p1",
                 "roomId":"r1","quantity":1,"adults":2,"children":0,"checkIn":"2027-04-12","checkOut":"2027-04-14"}"""));
        assertThat(quote.quantityAvailable()).isEqualTo(3);
        assertThat(quote.providerName()).isEqualTo("Saigon Garden");
        assertThat(quote.roomName()).isEqualTo("Twin");
        assertThat(quote.roomType()).isEqualTo("SINGLE_TWIN");
        assertThat(quote.images()).containsExactly("https://x/r.jpg");
        assertThat(quote.price().total()).isEqualTo(new Money(12_600, "USD"));
        assertThat(quote.discountPolicy()).isEqualTo(new DiscountPolicy("d1", 1));
        assertThat(quote.expiresAt()).isEqualTo(Instant.parse("2027-03-05T04:05:00Z"));
    }

    /** All messages about one booking share its key (#37 §5), also when the question is sent again. */
    @Test
    void theReviewQuestionIsKeyedByItsBooking() {
        pp.answer = request -> eligibility("true", "null");

        Eligibility answer = partner.reviewEligibility(CUSTOMER, "bkg_7");

        ConsumerRecord<String, String> sent = pp.received.getFirst();
        assertThat(json.readTree(sent.value()).path("operation").asString()).isEqualTo("booking.eligibility.get");
        assertThat(sentData()).isEqualTo(json.readTree("""
                {"bookingRef":"bkg_7","customerId":"457dc4b2-c157-57ca-8516-15ec868bbb99"}"""));
        assertThat(sent.key()).isEqualTo("bkg_7");
        assertThat(jdbc.sql("SELECT aggregate_key FROM kafka_request").query(String.class).single()).isEqualTo("bkg_7");
        assertThat(answer).isEqualTo(new Eligibility("bkg_7", CUSTOMER,
                UUID.fromString("9daf4ec4-f022-5c60-857c-7075316d9512"), true, LocalDate.of(2027, 4, 12),
                "Asia/Ho_Chi_Minh", null, Instant.parse("2027-04-12T03:00:00Z")));
    }

    @Test
    void aNoKeepsItsReason() {
        pp.answer = request -> eligibility("false", "\"STAY_NOT_STARTED\"");

        Eligibility answer = partner.reviewEligibility(CUSTOMER, "bkg_7");

        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo("STAY_NOT_STARTED");
    }

    /** Only one real true or false is evidence. Jackson would also turn "true" and 1 into true, and keep the last of two. */
    @ParameterizedTest
    @ValueSource(strings = {"null", "\"true\"", "\"false\"", "\"maybe\"", "1", "0", "{}", "false,\"eligible\":true",
        "true,\"eligible\":false"})
    void anAnswerWithoutTrueOrFalseIsUnavailable(String eligible) {
        pp.answer = request -> eligibility(eligible, "null");
        assertError(502, "PARTNER_UNAVAILABLE", () -> partner.reviewEligibility(CUSTOMER, "bkg_7"));
    }

    @Test
    void anAnswerWithoutEligibleIsUnavailable() {
        pp.answer = request -> ok("{\"bookingRef\":\"bkg_7\"}");
        assertError(502, "PARTNER_UNAVAILABLE", () -> partner.reviewEligibility(CUSTOMER, "bkg_7"));
    }

    /** All eight fields of External 6c are evidence. Left out and null must not look the same to the review. */
    @ParameterizedTest
    @ValueSource(strings = {"bookingRef", "customerId", "providerId", "eligible", "eligibleFrom", "timeZone", "reason",
            "checkedAt"})
    void anAnswerWithoutOneOfItsFieldsIsUnavailable(String field) {
        pp.answer = request -> eligibilityWhere(data -> data.remove(field));
        assertError(502, "PARTNER_UNAVAILABLE", () -> partner.reviewEligibility(CUSTOMER, "bkg_7"));
    }

    /** Jackson would turn a number into a text, or into a date. */
    @ParameterizedTest
    @ValueSource(strings = {"bookingRef", "customerId", "providerId", "eligibleFrom", "timeZone", "reason", "checkedAt"})
    void anAnswerWithANumberForATextIsUnavailable(String field) {
        pp.answer = request -> eligibilityWhere(data -> data.put(field, 7));
        assertError(502, "PARTNER_UNAVAILABLE", () -> partner.reviewEligibility(CUSTOMER, "bkg_7"));
    }

    /** Jackson reads all of these, but they are not the ids, the date and the time of the contract (#154 review). */
    @ParameterizedTest
    @CsvSource(textBlock = """
            customerId,   RX3EssFXV8qFFhXshou7mQ==
            providerId,   na9OxPAiXGCFfHB1MW2VEg==
            customerId,   457dc4b2c15757ca851615ec868bbb99
            providerId,   not-an-id
            eligibleFrom, 2027-04-12T19:05:00
            eligibleFrom, 2027-04-12T03:00:00Z
            eligibleFrom, 2027-4-12
            eligibleFrom, 2027-02-30
            eligibleFrom, +10000-04-12
            eligibleFrom, -0001-04-12
            checkedAt,    +10000-04-12T03:00:00Z
            checkedAt,    2027-04-12T03:00:00
            checkedAt,    2027-04-12
            checkedAt,    1807498800
            """)
    void anAnswerWithAnIdOrTimeInAnotherFormIsUnavailable(String field, String value) {
        pp.answer = request -> eligibilityWhere(data -> data.put(field, value));
        assertError(502, "PARTNER_UNAVAILABLE", () -> partner.reviewEligibility(CUSTOMER, "bkg_7"));
    }

    /** The same id and the same moment, written in another way the standards allow. */
    @Test
    void capitalsAndAnotherTimeZoneStayFine() {
        pp.answer = request -> eligibilityWhere(data -> data.put("customerId", CUSTOMER.toString().toUpperCase())
                .put("checkedAt", "2027-04-12T10:00:00.000+07:00"));

        Eligibility answer = partner.reviewEligibility(CUSTOMER, "bkg_7");

        assertThat(answer.customerId()).isEqualTo(CUSTOMER);
        assertThat(answer.checkedAt()).isEqualTo(Instant.parse("2027-04-12T03:00:00Z"));
    }

    @Test
    void anUnknownBookingIs404() {
        pp.answer = request -> failed("NOT_FOUND", "[]");

        assertError(404, "NOT_FOUND", () -> partner.reviewEligibility(CUSTOMER, "bkg_7"));
    }

    @Test
    void team11sRefusalsBecomeOurErrors() {
        pp.answer = request -> failed("NOT_FOUND", "[]");
        assertError(404, "NOT_FOUND");
        pp.answer = request -> failed("INSUFFICIENT_AVAILABILITY", "[]");
        assertError(409, "INSUFFICIENT_AVAILABILITY");
        pp.answer = request -> failed("SOLD_OUT", "[]"); // Team 11's own name for it at the quote
        assertError(409, "INSUFFICIENT_AVAILABILITY");
        pp.answer = request -> failed("INVALID_REQUEST", "[{\"field\":\"checkIn\",\"issue\":\"past\"}]");
        assertThat(assertError(400, "VALIDATION_FAILED").details()).containsExactly(new FieldIssue("checkIn", "past"));
        pp.answer = request -> failed("SOMETHING_ELSE", "null");
        assertError(502, "PARTNER_UNAVAILABLE");
    }

    @Test
    void aReplyWithoutThePromisedDataIsNotPassedOn() {
        pp.answer = request -> ok("null");
        assertError(502, "PARTNER_UNAVAILABLE");
        pp.answer = request -> ok("{}");
        assertError(502, "PARTNER_UNAVAILABLE");
        pp.answer = request -> ok("{\"cities\":\"none\"}");
        assertError(502, "PARTNER_UNAVAILABLE");
    }

    @Test
    void aPriceInAnotherCurrencyIsNotPassedOn() {
        pp.answer = request -> ok("""
                {"rooms":[{"roomId":"r1","branchId":"b1","name":"Deluxe Twin","quantityAvailable":3,
                  "pricePerNight":{"amount":7000,"currency":"VND"},"images":[],"amenities":[],
                  "premiumDiscount":null}],"nextCursor":null}""");

        ApiException error = catchThrowableOfType(ApiException.class, () -> partner.providerRooms("p1", QUERY));

        assertThat(error.code()).isEqualTo("PARTNER_UNAVAILABLE");
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status()));
    }

    /** An answer that breaks the envelope is still an answer: nobody waits longer, and we don't ask again. */
    @ParameterizedTest
    @ValueSource(strings = {"\"ok\":true,\"data\":null,\"error\":null", WITHOUT_OK})
    void anUnusableAnswerEndsTheWaitAtOnceAndIsNotAskedAgain(String outcome) {
        pp.answer = request -> outcome;
        long start = System.nanoTime();

        assertError(502, "PARTNER_UNAVAILABLE");

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(4));
        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status()));
    }

    @Test
    void aSearchWithoutAnAnswerStaysATimeoutForTheCustomer() {
        ApiException error = catchThrowableOfType(ApiException.class, () -> search.search(QUERY));

        assertThat(error.status().value()).isEqualTo(504);
        assertThat(error.code()).isEqualTo("PARTNER_TIMEOUT");
    }

    @Test
    void noAnswerGivesATimeoutAfterFiveSecondsAndTheResendRepeatsTheSameMessage() {
        long start = System.nanoTime();
        assertError(504, "PARTNER_TIMEOUT");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isBetween(Duration.ofMillis(4900), Duration.ofSeconds(6));

        pp.answer = request -> NO_CITIES; // Team 11 is back: the resend gets its answer, and nobody is waiting for it
        await().atMost(Duration.ofSeconds(10)).until(() -> "REPLIED".equals(status()));
        assertThat(pp.received).hasSize(2);
        assertThat(pp.received.get(1).value()).isEqualTo(pp.received.get(0).value());
        assertThat(pp.received.get(1).key()).isEqualTo(pp.received.get(0).key());
    }

    /**
     * Team 11's own contract has no names in the quote. The customer can still order, and the order shows them. The
     * quote only gives the time zone, so without the city of the customer's search every Vietnamese city is searched:
     * ten of them, and Viet Tri is the last by name.
     */
    @ParameterizedTest
    @CsvSource({", 10", "VN-VTR, 1"})
    void anOrderWorksWhenTheQuoteHasNoNames(String searchedCity, int searches) {
        String provider = "a0000000-0000-4000-8000-000000000012";
        pp.answer = request -> switch (request.path("operation").asString()) {
            case "booking.quote.create" -> ok("""
                    {"quoteId":"17-q%d","roomId":"r12","providerId":"%s","timeZone":"Asia/Ho_Chi_Minh","nights":2,
                     "quantityAvailable":3,"price":{"subtotal":{"amount":5800,"currency":"USD"},
                     "discount":{"amount":0,"currency":"USD"},"total":{"amount":5800,"currency":"USD"}},
                     "discountPolicy":null,"expiresAt":"%s"}"""
                    .formatted(searches, provider, Instant.now().plusSeconds(900)));
            case "catalogue.search" -> "VN-VTR".equals(request.path("data").path("cityId").asString()) ? ok("""
                    {"providers":[{"providerId":"%s","name":"Hung Temple Hotel","logoUrl":null,"type":"HOTEL",
                      "overallRating":null,"amenities":[],"roomTypes":["DOUBLE"],"roomSummaries":[{"roomId":"r12",
                      "roomType":"DOUBLE","quantityAvailable":3,"pricePerNight":{"amount":2900,"currency":"USD"}}]}],
                     "nextCursor":null}""".formatted(provider)) : ok("{\"providers\":[],\"nextCursor\":null}");
            default -> ok("""
                    {"rooms":[{"roomId":"r12","branchId":"b1","name":"Garden Double","quantityAvailable":3,
                      "pricePerNight":{"amount":2900,"currency":"USD"},"images":["https://x/r12.jpg"],"amenities":[],
                      "premiumDiscount":null}],"nextCursor":null}""");
        };
        UUID customer = jdbc.sql("""
                INSERT INTO account (email_normalized, calling_code, national_number, password_hash, auth_method, role,
                                     status, activated_at)
                VALUES (:email, '+84', :number, '$argon2id$test-only', 'LOCAL', 'CUSTOMER', 'ACTIVE', now())
                RETURNING account_id""").param("email", "no-names-" + searches + "@example.com")
                .param("number", String.valueOf(901_234_500 + searches)).query(UUID.class).single();
        jdbc.sql("INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (:id, 'VN', '2000-01-01')")
                .param("id", customer).update();

        var order = orders.create(customer, new CreateOrderRequest(provider, "r12", LocalDate.of(2027, 4, 12),
                LocalDate.of(2027, 4, 14), 1, 2, 0, "Lan Tran", searchedCity));

        assertThat(order.providerName()).isEqualTo("Hung Temple Hotel");
        assertThat(order.roomName()).isEqualTo("Garden Double");
        assertThat(json.readTree(jdbc.sql("SELECT room_snapshot::text FROM booking_order WHERE order_id = :id")
                .param("id", order.orderId()).query(String.class).single())).isEqualTo(json.readTree("""
                {"providerName":"Hung Temple Hotel","roomName":"Garden Double","roomType":"DOUBLE",
                 "images":["https://x/r12.jpg"]}"""));
        assertThat(pp.received).extracting(sent -> json.readTree(sent.value()).path("operation").asString())
                .startsWith("booking.quote.create").endsWith("catalogue.provider.get")
                .filteredOn("catalogue.search"::equals).hasSize(searches);
    }

    @Test
    void anAnswerThatComesAfterTheCustomerLeftClosesTheRequest() {
        CountDownLatch customerLeft = new CountDownLatch(1);
        pp.answer = request -> {
            waitFor(customerLeft);
            return NO_CITIES;
        };

        assertError(504, "PARTNER_TIMEOUT");
        customerLeft.countDown();

        await().atMost(Duration.ofSeconds(5)).until(() -> "REPLIED".equals(status()));
        assertThat(pp.received).hasSize(1); // answered before the first resend was due
    }

    /** The 5 s are for everything the customer waits for: saving the request, sending it, and the answer. */
    @Test
    void aBlockedSaveDoesntKeepTheCustomerLongerAndTheRequestIsStillSentLater() throws Exception {
        pp.answer = request -> NO_CITIES;
        try (Connection other = database.getConnection(); Statement lock = other.createStatement()) {
            other.setAutoCommit(false);
            lock.execute("LOCK TABLE kafka_request IN ACCESS EXCLUSIVE MODE");
            try {
                var asked = CompletableFuture.supplyAsync(
                        () -> catchThrowableOfType(ApiException.class, () -> search.search(QUERY)));

                assertThat(asked).succeedsWithin(Duration.ofSeconds(6)).satisfies(error -> {
                    assertThat(error.status().value()).isEqualTo(504);
                    assertThat(error.code()).isEqualTo("PARTNER_TIMEOUT");
                });
            } finally {
                other.rollback();
            }
        }

        await().atMost(Duration.ofSeconds(10)).until(() -> "REPLIED".equals(status()));
        assertThat(pp.received).hasSize(1);
    }

    /** The caller would hold a database connection for up to 5 s. */
    @Test
    void askingInsideATransactionIsRefused() {
        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(open -> partner.cities()))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(pp.received).isEmpty();
    }

    @Test
    void aRequestLeftOpenByARestartIsSentAgain() {
        // What a crash right after the save leaves behind: a row, and nobody in memory waiting for it.
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO kafka_request (request_id, topic, reply_topic, operation, aggregate_type, aggregate_key,
                                           payload, attempt_count, last_sent_at, next_retry_at)
                VALUES (?, 'pp.requests', 'pp.responses', 'catalogue.cities.list', 'CATALOGUE', ?,
                        ?::jsonb, 1, now(), now())""")
                .params(id, id.toString(), "{\"correlationId\":\"%s\",\"operation\":\"catalogue.cities.list\"}".formatted(id))
                .update();
        pp.answer = request -> NO_CITIES;

        await().atMost(Duration.ofSeconds(10)).until(() -> "REPLIED".equals(status()));
        assertThat(pp.received.getFirst().key()).isEqualTo(id.toString());
    }

    @Test
    void badStrayAndRepeatedRepliesDontDisturbTheNextAnswer() {
        pp.answer = request -> {
            String id = request.path("correlationId").asString();
            pp.raw("not json");
            pp.reply("not-one-of-our-ids", "catalogue.cities.list", NO_CITIES);
            pp.reply(UUID.randomUUID().toString(), "catalogue.cities.list", NO_CITIES);
            pp.reply(id, "catalogue.search", NO_CITIES); // our id, but another operation
            pp.reply(id, "catalogue.search", WITHOUT_OK);
            pp.reply(UUID.randomUUID().toString(), "catalogue.cities.list", WITHOUT_OK);
            pp.raw("""
                    {"schemaVersion":"1.0","messageId":"m","correlationId":"%s","operation":"catalogue.cities.list",
                     "source":"sea:other","target":"sea:cp","sentAt":"2027-01-10T09:00:01Z",%s}""".formatted(id, WITHOUT_OK));
            pp.reply(id, "catalogue.cities.list", ok("""
                    {"cities":[{"cityId":"AU-SYD","name":"Sydney","countryCode":"AU","timeZone":"Australia/Sydney"}]}"""));
            return NO_CITIES; // the same reply once more: the first one counts
        };

        assertThat(partner.cities()).extracting(City::cityId).containsExactly("AU-SYD");
        assertThat(partner.cities()).extracting(City::cityId).containsExactly("AU-SYD");
    }

    private ApiException assertError(int status, String code) {
        return assertError(status, code, partner::cities);
    }

    private static ApiException assertError(int status, String code, ThrowingCallable ask) {
        ApiException error = catchThrowableOfType(ApiException.class, ask);
        assertThat(error).isNotNull();
        assertThat(error.status().value()).isEqualTo(status);
        assertThat(error.code()).isEqualTo(code);
        return error;
    }

    private JsonNode sentData() {
        return json.readTree(pp.received.getFirst().value()).path("data");
    }

    private String status() {
        return jdbc.sql("SELECT status FROM kafka_request").query(String.class).optional().orElse("NOT SAVED YET");
    }

    private static void waitFor(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Only an IANA name says when the first day starts. PostgreSQL can't even read the one with the zero character. */
    @ParameterizedTest
    @ValueSource(strings = {"Asia/Ho_Chi_Minh\u0000", "Asia/Ho_Chi_Minh ", "Mars/Olympus", "+07:00"})
    void anAnswerWithAnUnknownTimeZoneIsUnavailable(String timeZone) {
        pp.answer = request -> eligibilityWhere(data -> data.put("timeZone", timeZone));
        assertError(502, "PARTNER_UNAVAILABLE", () -> partner.reviewEligibility(CUSTOMER, "bkg_7"));
    }

    private static String ok(String data) {
        return "\"ok\":true,\"data\":" + data + ",\"error\":null";
    }

    private static String eligibility(String eligible, String reason) {
        return ok("""
                {"bookingRef":"bkg_7","customerId":"457dc4b2-c157-57ca-8516-15ec868bbb99",
                 "providerId":"9daf4ec4-f022-5c60-857c-7075316d9512","eligible":%s,"eligibleFrom":"2027-04-12",
                 "timeZone":"Asia/Ho_Chi_Minh","reason":%s,"checkedAt":"2027-04-12T03:00:00Z"}"""
                .formatted(eligible, reason));
    }

    /** A complete "yes", changed in one place. */
    private String eligibilityWhere(Consumer<ObjectNode> change) {
        ObjectNode reply = (ObjectNode) json.readTree("{" + eligibility("true", "null") + "}");
        change.accept((ObjectNode) reply.path("data"));
        String text = reply.toString();
        return text.substring(1, text.length() - 1);
    }

    private static String failed(String code, String details) {
        return "\"ok\":false,\"data\":null,\"error\":{\"code\":\"%s\",\"message\":\"no\",\"details\":%s}"
                .formatted(code, details);
    }
}
