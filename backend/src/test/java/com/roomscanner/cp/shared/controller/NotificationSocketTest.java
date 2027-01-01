package com.roomscanner.cp.shared.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.account.service.AuthInternalApi;
import com.roomscanner.cp.eventnotification.api.*;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.security.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"cp.auth.origin=http://localhost:5173","cp.socket.heartbeat-ms=700","cp.socket.pong-ms=1500",
                "cp.notifications.delivery-timer=false"})
@Import(TestcontainersConfiguration.class)
@ActiveProfiles({"test","live-notifications"})
class NotificationSocketTest {
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withCommand("redis-server","--requirepass","test-only").withExposedPorts(6379);
    private static final String ORIGIN = "http://localhost:5173";
    private static final UUID USER = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private static final String PONG = "{\"type\":\"pong\"}";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        REDIS.start();
        r.add("cp.redis.auth.host",REDIS::getHost);
        r.add("cp.redis.auth.port",REDIS::getFirstMappedPort);
        r.add("cp.redis.auth.password",() -> "test-only");
        for (var name : List.of("access","passport")) {
            byte[] key = new byte[32];
            new java.security.SecureRandom().nextBytes(key);
            var value = Base64.getEncoder().encodeToString(key);
            r.add("cp.auth."+name+"-key",() -> value);
        }
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate core;
    @Autowired NotificationPusher push;
    @Autowired ObjectMapper json;
    @Autowired AccessTokens tokens;
    @Autowired AuthInternalApi auth;
    @MockitoSpyBean NotificationPushEligibility eligibility;
    @MockitoSpyBean AuthRedis redis;
    final HttpClient http = HttpClient.newHttpClient();
    final List<Peer> peers = new ArrayList<>();

    @Test
    void liveProfileHasOnlyTheSocketPusher(@Autowired List<NotificationPusher> pushers) {
        assertThat(pushers).containsExactly(push);
        assertThat(push).isInstanceOf(NotificationSocket.class);
    }

    @BeforeEach
    void start() {
        // Outbox jobs have no account FK. Leave no earlier job for deliverPending(1).
        core.execute("TRUNCATE core_outbox, account CASCADE");
        core.update("""
                INSERT INTO account(account_id,email_normalized,calling_code,national_number,auth_method,role,status,activated_at)
                VALUES (?,'a@example.test','+84','912345678','SSO','CUSTOMER','ACTIVE',now()),
                       (?,'b@example.test','+84','923456789','SSO','CUSTOMER','ACTIVE',now())
                """,USER,OTHER);
    }

    @AfterEach
    void stop() {
        for (var peer: peers) {
            if (!peer.socket.isOutputClosed()) peer.socket.sendClose(1000,"");
        }
        for (var peer: peers) peer.closed.orTimeout(3,TimeUnit.SECONDS).exceptionally(ex -> -1).join();
        http.shutdownNow();
    }

    String token(UUID user) {
        UUID family = UUID.randomUUID();
        core.update("""
                INSERT INTO refresh_token(account_id,family_id,token_hash,issued_at,expires_at)
                VALUES (?,?,sha256(uuid_send(gen_random_uuid())),now(),now()+interval '1 hour')
                """, user,family);
        return tokens.issue(new CurrentPrincipal(user,"CUSTOMER",family),1,Instant.now().plusSeconds(300)).value();
    }

    private static class Peer implements WebSocket.Listener {
        final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
        final CompletableFuture<Integer> closed = new CompletableFuture<>();
        final CountDownLatch ping = new CountDownLatch(1);
        final StringBuilder buffer = new StringBuilder();
        volatile boolean respond = true;
        WebSocket socket;

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence text, boolean last) {
            buffer.append(text);
            if (last) {
                String full = buffer.toString();
                buffer.setLength(0);
                if (full.equals("{\"type\":\"ping\"}")) {
                    if (respond) ws.sendText(PONG,true);
                    ping.countDown();
                } else frames.add(full);
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws,int status,String reason) {
            closed.complete(status);
            return null;
        }

        void send(String body) { socket.sendText(body,true).join(); }
        void auth(String value) { send("{\"type\":\"auth\",\"accessToken\":\""+value+"\"}"); }
        String receive() throws Exception { return frames.poll(4,TimeUnit.SECONDS); }
        int code() throws Exception { return closed.get(8,TimeUnit.SECONDS); }
    }

    URI endpoint(String suffix) {
        return URI.create("ws://127.0.0.1:"+port+"/ws/notifications"+suffix);
    }

    Peer open() throws Exception {
        var peer = new Peer();
        peer.socket = http.newWebSocketBuilder().header("Origin",ORIGIN)
                .buildAsync(endpoint(""),peer).get(5,TimeUnit.SECONDS);
        peers.add(peer);
        return peer;
    }

    Peer ready(String token) throws Exception {
        var peer = open();
        peer.auth(token);
        assertThat(json.readTree(peer.receive()).get("type").asString()).isEqualTo("auth.ok");
        return peer;
    }

    NotificationView booking() {
        // Use the §9a wire fixture. cancellationStatus is optional on an ordinary confirmation.
        var details = json.readValue("""
                {"orderId":"%s","bookingRef":"ref","bookingStatus":"CONFIRMED","returnPayoutStatus":null}
                """.formatted(UUID.randomUUID()), NotificationView.BookingInfo.class);
        return new NotificationView(UUID.randomUUID(),NotificationKind.BOOKING,"Confirmed","Ready",
                Instant.now(),null,null,null,null,details,null);
    }

    private UUID saveEventNotice(NotificationApi notifications) {
        core.update("INSERT INTO customer(customer_id,residence_country_code,birthday) VALUES (?,'AU',DATE '2000-01-01')", USER);
        core.update("""
                INSERT INTO premium_subscription(customer_id,purchase_key,amount_minor,currency,purchase_status,
                                                 starts_at,ends_at,payment_ref)
                VALUES (?,gen_random_uuid(),10000,'USD','PAID',now()-interval '1 day',now()+interval '1 year','pi_event')
                """, USER);
        UUID event = core.queryForObject("""
                INSERT INTO regional_event(city_id,created_by_account_id,name,description,location,starts_at,ends_at)
                VALUES ('AU-SYD',?,'Harbour Lights','Test event','Circular Quay',now(),now()+interval '1 day')
                RETURNING event_id
                """, UUID.class, OTHER);
        UUID favorite = core.queryForObject("""
                INSERT INTO event_favorite(customer_id,event_id,notify_at,scheduled_event_version)
                VALUES (?,?,now(),1) RETURNING favorite_id
                """, UUID.class, USER, event);
        notifications.notifyEventSuggestion(new EventSuggestionNotice(favorite, 1, List.of()));
        return favorite;
    }

    @Test
    void realWorkerDeliversAnEligibleEvent(@Autowired NotificationApi notifications) throws Exception {
        var owner = ready(token(USER));
        UUID favorite = saveEventNotice(notifications);
        notifications.deliverPending(1);

        UUID id = sentEventId(favorite);
        var frame = json.readTree(owner.receive());
        assertThat(frame.path("type").asString()).isEqualTo("notification.created");
        assertThat(frame.path("notification").path("kind").asString()).isEqualTo("EVENT");
        assertThat(frame.path("notification").path("notificationId").asString()).isEqualTo(id.toString());
    }

    @Test
    void removedFavouriteIsRecheckedBetweenEnqueueAndSend(@Autowired NotificationApi notifications) throws Exception {
        var owner = ready(token(USER));
        UUID favorite = saveEventNotice(notifications);
        UUID id = core.queryForObject("SELECT notification_id FROM notification WHERE favorite_instance_id=?",
                UUID.class, favorite);
        Thread worker = Thread.currentThread();
        var checked = new CountDownLatch(1);
        var removed = new CountDownLatch(1);
        // Pause after the socket's first real check, outside the worker transaction.
        // The service still decides every result against PostgreSQL, including the final check.
        doAnswer(call -> {
            boolean allowed = (boolean) call.callRealMethod();
            if (Thread.currentThread() != worker && allowed) {
                checked.countDown();
                if (!removed.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Removal timed out");
            }
            return allowed;
        }).when(eligibility).mayPush(USER, id);

        try {
            notifications.deliverPending(1);
            assertThat(checked.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(core.update("DELETE FROM event_favorite WHERE favorite_id=?", favorite)).isOne();
        } finally {
            removed.countDown();
        }

        // FIFO marker proves the socket progressed past the dropped EVENT without a sleep.
        var marker = booking();
        assertThat(push.pushToCustomer(USER, marker)).isEqualTo(PushResult.ACCEPTED);
        var next = json.readTree(owner.receive()).path("notification");
        assertThat(next.path("notificationId").asString()).isEqualTo(marker.notificationId().toString());
        assertThat(sentEventId(favorite)).isEqualTo(id);
    }

    private UUID sentEventId(UUID favorite) {
        // SENT means the worker handed the frame off, even if the final socket gate later drops it.
        return core.queryForObject("""
                SELECT n.notification_id FROM notification n JOIN core_outbox o
                  ON o.aggregate_type='NOTIFICATION' AND o.aggregate_key=n.notification_id::text
                WHERE n.favorite_instance_id=? AND n.delivery_status='SENT' AND o.delivered_at IS NOT NULL
                """, UUID.class, favorite);
    }

    @Test
    void onlyCommittedBookingNoticesReachTheOwnerAndTheInbox(
            @Autowired NotificationApi notifications, @Autowired TransactionTemplate tx) throws Exception {
        core.update("INSERT INTO customer(customer_id,residence_country_code,birthday) VALUES (?,'AU',DATE '2000-01-01')", USER);
        UUID order = core.queryForObject("""
                INSERT INTO booking_order(customer_id,provider_id,room_id,quote_id,quote_expires_at,check_in,check_out,
                  property_time_zone,quantity,adults,children,membership_at_quote,subtotal_minor,total_minor,currency,room_snapshot)
                VALUES (?, 'a0000000-0000-4000-8000-000000000004','room-1','qte_socket',now(),DATE '2027-03-01',
                  DATE '2027-03-03','Australia/Sydney',1,2,0,'STANDARD',12600,12600,'USD','{}')
                RETURNING order_id
                """, UUID.class, USER);
        var notice = new BookingNotice(USER, order, 3, BookingNoticeType.CANCELLED, "bkg_socket",
                BookingStatus.CANCELLED, PayoutStatus.PENDING, "Harbour Inn", "Double Room",
                LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 3), 1, new Money(12600, "USD"));
        String bearer = token(USER);
        var owner = ready(bearer);
        var other = ready(token(OTHER));
        UUID rolledBack = tx.execute(status -> {
            notifications.notifyBookingOutcome(notice);
            UUID provisional = core.queryForObject("SELECT notification_id FROM notification WHERE order_id=?", UUID.class, order);
            status.setRollbackOnly();
            return provisional;
        });
        assertThat(rolledBack).isNotNull();
        assertThat(core.queryForObject("SELECT count(*) FROM core_outbox WHERE aggregate_type='NOTIFICATION' AND aggregate_key=?",
                Integer.class, rolledBack.toString())).isZero();
        notifications.deliverPending(10);
        assertThat(core.queryForObject("SELECT count(*) FROM notification WHERE order_id=?", Integer.class, order)).isZero();
        assertThat(owner.frames.poll(250, TimeUnit.MILLISECONDS)).isNull();

        notifications.notifyBookingOutcome(notice);
        notifications.notifyBookingOutcome(notice);
        notifications.deliverPending(10);
        UUID id = core.queryForObject("""
                SELECT n.notification_id FROM notification n JOIN core_outbox o
                  ON o.aggregate_type='NOTIFICATION' AND o.aggregate_key=n.notification_id::text
                WHERE n.order_id=? AND n.delivery_status='SENT' AND o.delivered_at IS NOT NULL
                """, UUID.class, order);
        var frame = json.readTree(owner.receive());
        assertThat(frame.path("type").asString()).isEqualTo("notification.created");
        assertThat(frame.path("notification").path("notificationId").asString()).isEqualTo(id.toString());
        assertThat(frame.path("notification").path("booking").path("bookingStatus").asString()).isEqualTo("CANCELLED");
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/notifications"))
                .header("Authorization", "Bearer " + bearer).timeout(Duration.ofSeconds(5)).GET().build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        var items = json.readTree(response.body()).path("items");
        assertThat(items.size()).isOne();
        assertThat(items.get(0).path("notificationId").asString()).isEqualTo(id.toString());
        assertThat(other.frames.poll(250, TimeUnit.MILLISECONDS)).isNull();
        assertThat(owner.frames.poll(250, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void acceptsBrowserUpgradeWithoutNegotiatingCompression() throws Exception {
        try (var client = new java.net.Socket("127.0.0.1",port)) {
            client.setSoTimeout(4000);
            var request = """
                    GET /ws/notifications HTTP/1.1
                    Host: 127.0.0.1:%d
                    Origin: %s
                    Connection: Upgrade
                    Upgrade: websocket
                    Sec-WebSocket-Version: 13
                    Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==
                    Sec-WebSocket-Extensions: permessage-deflate; client_max_window_bits

                    """.formatted(port,ORIGIN).replace("\n","\r\n");
            client.getOutputStream().write(request.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            var reader = new java.io.BufferedReader(new java.io.InputStreamReader(client.getInputStream()));
            assertThat(reader.readLine()).startsWith("HTTP/1.1 101");
            for (String line; !(line=reader.readLine()).isEmpty();) {
                assertThat(line).doesNotContainIgnoringCase("Sec-WebSocket-Extensions");
            }
        }
    }

    @Test
    void rejectsMissingWrongOriginAndCredentialsInUrl() {
        for (var origin: List.of("","null","https://other.test",ORIGIN)) {
            var builder = http.newWebSocketBuilder();
            if (!origin.isEmpty()) builder.header("Origin",origin);
            var pending = builder.buildAsync(endpoint(origin.equals(ORIGIN) ? "?token=bad":""),new Peer());
            assertThatThrownBy(() -> pending.get(5,TimeUnit.SECONDS)).hasCauseInstanceOf(WebSocketHandshakeException.class);
        }
    }

    @Test
    void realWebSocketDeliversOnlyToTheAuthenticatedCustomerAndClosesTheLoggedOutFamily() throws Exception {
        String one = token(USER);
        var first = ready(one);
        var second = ready(token(USER));
        var other = ready(token(OTHER));
        var notice = booking();
        assertThat(push.pushToCustomer(USER,notice)).isEqualTo(PushResult.ACCEPTED);
        String body = first.receive();
        assertThat(second.receive()).isEqualTo(body);
        assertThat(json.readTree(body).path("notification")).isEqualTo(json.valueToTree(notice));
        assertThat(body).contains("notification.created",notice.notificationId().toString(),"\"readAt\":null")
                .doesNotContain(USER.toString(),"recipient","eligibility","accessToken");
        assertThat(other.frames).isEmpty();
        auth.logout(tokens.verify(one),null);
        assertThat(first.code()).isEqualTo(4401);
        assertThat(push.pushToCustomer(USER,booking())).isEqualTo(PushResult.ACCEPTED);
        assertThat(second.receive()).contains("Confirmed");
        assertThat(other.frames).isEmpty();
    }

    @Test
    void expiresUnauthenticatedSocketAndRejectsDuplicateAuth() throws Exception {
        var idle = open();
        assertThat(push.pushToCustomer(USER,booking())).isEqualTo(PushResult.OFFLINE);
        var second = ready(token(USER));
        second.auth(token(OTHER));
        assertThat(second.code()).isEqualTo(1008);
        assertThat(idle.code()).isEqualTo(4408);
        assertThat(idle.frames).isEmpty();
    }

    @Test
    void malformedInvalidAndAdminFramesNeverRegister() throws Exception {
        for (var frame: List.of(PONG,"{}","{\"type\":\"auth\",\"accessToken\":\"bad\",\"customerId\":1}",
                "{\"type\":\"auth\",\"type\":\"auth\",\"accessToken\":\"bad\"}")) {
            var peer = open();
            peer.send(frame);
            assertThat(peer.code()).isEqualTo(1008);
        }
        var invalid = open();
        invalid.auth("bad");
        assertThat(invalid.code()).isEqualTo(4401);
        var admin = open();
        admin.auth(tokens.issue(new CurrentPrincipal(USER,"ADMIN",UUID.randomUUID()),1,Instant.now().plusSeconds(90)).value());
        assertThat(admin.code()).isEqualTo(4403);
        assertThat(push.pushToCustomer(USER,booking())).isEqualTo(PushResult.OFFLINE);
    }

    @Test
    void rechecksFavouriteAtSendAndFailsClosedOnUnknownEligibility() throws Exception {
        var peer = ready(token(USER));
        var event = new NotificationView(UUID.randomUUID(),NotificationKind.EVENT,"Private","Text",Instant.now(),null,
                new NotificationView.EventInfo(UUID.randomUUID(),"Demo","city","address",Instant.now()),
                List.of(),"/search?cityId=city",null,null);
        doReturn(false, true, true).doThrow(new DataAccessResourceFailureException("test"))
                .when(eligibility).mayPush(USER, event.notificationId());
        for (int i=0; i<3; i++) assertThat(push.pushToCustomer(USER,event)).isEqualTo(PushResult.ACCEPTED);
        assertThat(peer.receive()).contains("Private");
        assertThat(peer.code()).isEqualTo(1011);
        assertThat(peer.frames).isEmpty();
        verify(eligibility,times(4)).mayPush(USER,event.notificationId());
    }

    @Test
    void changedEligibilityAtFinalSendSuppressesOnlyThatEvent() throws Exception {
        var peer = ready(token(USER));
        var event = new NotificationView(UUID.randomUUID(),NotificationKind.EVENT,"Private","Text",Instant.now(),null,
                new NotificationView.EventInfo(UUID.randomUUID(),"Demo","city","address",Instant.now()),
                List.of(),"/search?cityId=city",null,null);
        doReturn(true, false).when(eligibility).mayPush(USER, event.notificationId());
        push.pushToCustomer(USER,event);
        push.pushToCustomer(USER,booking());
        assertThat(peer.receive()).contains("Confirmed").doesNotContain("Private");
        verify(eligibility,times(2)).mayPush(USER,event.notificationId());
    }

    @Test
    void aSixthSessionIsTemporaryPressureNotAProtocolViolation() throws Exception {
        for (int i = 0; i < 5; i++) ready(token(USER));
        var extra = open();
        extra.auth(token(USER));
        assertThat(extra.code()).isEqualTo(1011);
        assertThat(extra.frames).isEmpty();
    }

    @Test
    void heartbeatsRecheckRevocationAndRequireAPong() throws Exception {
        var first = ready(token(USER));
        var silent = ready(token(OTHER));
        silent.respond = false;
        assertThat(first.ping.await(3,TimeUnit.SECONDS)).isTrue();
        core.update("UPDATE account SET auth_version=2 WHERE account_id=?",USER);
        assertThat(first.code()).isEqualTo(4401);
        assertThat(silent.code()).isEqualTo(4410);
    }

    @Test
    void expiredAccessClosesEvenWhileUnderlyingFamilyRemainsLive() throws Exception {
        var access = tokens.verify(token(USER));
        var peer = ready(tokens.issue(access.user(),1,Instant.now().plusSeconds(3)).value());
        assertThat(peer.code()).isEqualTo(4401);
        assertThat(push.pushToCustomer(USER,booking())).isEqualTo(PushResult.OFFLINE);
    }

    @Test
    void explicitlyRevokedAccessIsNotEnoughEvenIfFamilyStillActive() throws Exception {
        var raw = token(USER);
        var peer = ready(raw);
        redis.revoke(tokens.verify(raw));
        push.pushToCustomer(USER,booking());
        assertThat(peer.code()).isEqualTo(4401);
        assertThat(peer.frames).isEmpty();
    }

    @Test
    void oversizedAndBinaryInputsAreNotAccepted() throws Exception {
        var binary = open();
        binary.socket.sendBinary(java.nio.ByteBuffer.wrap(new byte[]{1}),true).join();
        assertThat(binary.code()).isEqualTo(1008);
        var tooBig = open();
        tooBig.socket.sendText("a".repeat(10000),false).join();
        tooBig.socket.sendText("b".repeat(10000),true).join();
        assertThat(tooBig.code()).isEqualTo(1009);
    }

    NotificationView blockedEvent(CountDownLatch entered, CountDownLatch release) {
        var event = new NotificationView(UUID.randomUUID(),NotificationKind.EVENT,"Private","Text",Instant.now(),null,
                new NotificationView.EventInfo(UUID.randomUUID(),"Demo","city","address",Instant.now()),
                List.of(),"/search?cityId=city",null,null);
        doAnswer(call -> {
            entered.countDown();
            return release.await(6,TimeUnit.SECONDS);
        }).when(eligibility).mayPush(USER, event.notificationId());
        return event;
    }

    @Test
    void accountDisabledDuringSlowEventCheckCannotReceiveQueuedData() throws Exception {
        var peer = ready(token(USER));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try {
            push.pushToCustomer(USER,blockedEvent(entered,release));
            assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();
            push.pushToCustomer(USER,booking());
            core.update("UPDATE account SET status='DISABLED' WHERE account_id=?",USER);
        } finally {
            release.countDown();
        }
        assertThat(peer.code()).isEqualTo(4401);
        assertThat(peer.frames).isEmpty();
    }

    @Test
    void queueIsBoundedWhileEligibilityCheckBlocksAndOtherCustomersStillReceive() throws Exception {
        var peer = ready(token(USER));
        var other = ready(token(OTHER));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try {
            push.pushToCustomer(USER,blockedEvent(entered,release));
            assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();
            push.pushToCustomer(OTHER,booking());
            assertThat(other.receive()).contains("Confirmed");
            var result = PushResult.ACCEPTED;
            for (int i=0;i<101 && result == PushResult.ACCEPTED;i++) result = push.pushToCustomer(USER,booking());
            assertThat(result).isEqualTo(PushResult.RETRY);
            assertThat(peer.code()).isEqualTo(1011);
            assertThat(peer.frames).isEmpty();
        } finally {
            release.countDown();
        }
    }

    @Test
    void redisFailureClosesWithoutSendingBusinessPayload() throws Exception {
        var peer = ready(token(USER));
        doThrow(new DataAccessResourceFailureException("test")).when(redis).revoked(any());
        push.pushToCustomer(USER,booking());
        assertThat(peer.code()).isEqualTo(1011);
        assertThat(peer.frames).isEmpty();
    }
}
