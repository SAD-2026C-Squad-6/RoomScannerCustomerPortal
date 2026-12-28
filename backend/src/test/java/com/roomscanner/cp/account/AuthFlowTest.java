package com.roomscanner.cp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.account.dto.AccountRequests.Login;
import com.roomscanner.cp.account.repository.IdentityRepository;
import com.roomscanner.cp.account.repository.ProfileRepository;
import com.roomscanner.cp.account.service.AuthInternalApi;
import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.email.EmailTemplate;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.AccessTokens;
import com.roomscanner.cp.shared.security.AuthRedis;
import jakarta.servlet.http.Cookie;
import java.net.HttpCookie;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {"cp.auth.origin=https://portal.test", "cp.notifications.activation-enabled=true"})
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class AuthFlowTest {
    static final String ORIGIN = "https://portal.test";
    static final String LOGIN = """
            {"identifier":"case@example.org","password":"Test!pass1"}
            """;
    static final String REGISTER = """
            {"email":"Case@example.org","password":"Test!pass1","repeatPassword":"Test!pass1",
             "phone":{"callingCode":"+84","number":"912345678"},"countryOfResidence":"VN",
             "birthday":"2000-02-29","passportNumber":"PX1234567"}
            """;
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withCommand("redis-server", "--requirepass", "test-only").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        REDIS.start();
        properties.add("cp.redis.auth.host", REDIS::getHost);
        properties.add("cp.redis.auth.port", REDIS::getFirstMappedPort);
        properties.add("cp.redis.auth.password", () -> "test-only");
        for (String name : new String[]{"access", "passport"}) {
            byte[] bytes = new byte[32];
            new java.security.SecureRandom().nextBytes(bytes);
            String value = java.util.Base64.getEncoder().encodeToString(bytes);
            properties.add("cp.auth." + name + "-key", () -> value);
        }
    }

    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy filters;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper mapper;
    @Autowired AccessTokens tokens;
    @Autowired com.roomscanner.cp.shared.security.AccountKeys keys;
    @Autowired AuthInternalApi auth;
    @Autowired com.roomscanner.cp.eventnotification.api.ActivationQueueApi queue;
    @MockitoSpyBean com.roomscanner.cp.eventnotification.repository.NotificationActivationRepository jobsDb;
    @MockitoSpyBean IdentityRepository identities;
    @MockitoSpyBean ProfileRepository profileRows;
    @MockitoSpyBean com.roomscanner.cp.account.repository.AvatarStore avatars;
    @Autowired @Qualifier(RedisConfig.AUTH) StringRedisTemplate redis;
    // Tests drive queue delivery explicitly, including retries and obsolete messages.
    @MockitoBean(name = "notificationActivationTimer") Object activationTimer;
    @MockitoBean EmailSender sender;
    @MockitoBean software.amazon.awssdk.services.s3.S3Client storage;
    final AtomicReference<String> activation = new AtomicReference<>();
    MockMvc mvc;
    Cookie csrf;

    @BeforeEach
    void setup() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filters).build();
        db.execute("TRUNCATE account, core_outbox CASCADE");
        db.update("INSERT INTO country(country_code,name) VALUES('VN','Vietnam') ON CONFLICT DO NOTHING");
        for (String route : java.util.List.of("login", "register", "activate", "refresh", "resend")) {
            redis.delete(route + "-source:127.0.0.1");
        }
        doAnswer(call -> {
            Map<String, String> data = call.getArgument(2);
            assertThat(data.get("activationUrl")).startsWith(ORIGIN + "/activate?token=");
            activation.set(data.get("activationUrl").split("token=")[1]);
            return null;
        }).when(sender).send(eq("case@example.org"), eq(EmailTemplate.ACCOUNT_ACTIVATION), anyMap());
        bootstrap();
    }

    @Test
    void googleWithoutCredentialsReturnsToTheAppWithoutEchoingTheQuery() throws Exception {
        for (var path : java.util.List.of("/auth/sso/google", "/auth/sso/google/callback")) {
            mvc.perform(get(path).secure(true).header("Authorization", "Bearer stale")
                            .param("code", "private").param("state", "private"))
                    .andExpect(status().isFound())
                    .andExpect(redirectedUrl(ORIGIN + "/auth/sso/result?error=SSO_UNAVAILABLE"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"))
                    .andExpect(header().doesNotExist("Set-Cookie"));
        }
        for (var path : java.util.List.of("/auth/sso/session", "/auth/sso/register")) {
            mvc.perform(write(path).header("Authorization", "Bearer stale").content("{}"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("SSO_UNAVAILABLE"));
            mvc.perform(post(path).secure(true).header("Origin", ORIGIN))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
            mvc.perform(post(path).secure(true).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                            .header("Origin", "https://other.test"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        }
    }

    void bootstrap() throws Exception {
        csrf = mvc.perform(get("/auth/csrf").secure(true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(csrf).isNotNull();
    }

    MockHttpServletRequestBuilder write(String path) {
        return post(path).secure(true).header("Origin", ORIGIN).cookie(csrf)
                .header("X-XSRF-TOKEN", csrf.getValue()).contentType("application/json");
    }

    void register() throws Exception {
        mvc.perform(write("/auth/register").content(REGISTER)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_ACTIVATION"));
    }

    void activate() throws Exception {
        mvc.perform(get("/auth/activate").param("token", activation.get())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    record Credentials(String bearer, Cookie cookie) {}

    Credentials credentials(ResultActions result) throws Exception {
        var response = result.andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.expiresIn").isNumber()).andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andReturn().getResponse();
        var header = response.getHeaders("Set-Cookie").stream().filter(s -> s.startsWith("__Host-rs-refresh="))
                .findFirst().orElseThrow();
        assertThat(header).contains("HttpOnly", "Secure", "Path=/", "SameSite=Lax").doesNotContain("Domain=");
        var cookie = HttpCookie.parse(header).getFirst();
        return new Credentials(mapper.readTree(response.getContentAsString()).get("accessToken").asString(),
                new Cookie(cookie.getName(), cookie.getValue()));
    }

    Credentials signIn() throws Exception {
        register();
        activate();
        var session = credentials(mvc.perform(write("/auth/login").content(LOGIN)));
        bootstrap();
        return session;
    }

    @Test
    void noPartnerRestBypassAndOnlyExactStripePostSkipsBrowserChecks() throws Exception {
        for (String path : java.util.List.of("/booking-outcomes", "/webhooks/stripe/")) {
            mvc.perform(post(path).secure(true).header("Origin", ORIGIN))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
            mvc.perform(post(path).secure(true).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        }
        mvc.perform(put("/webhooks/stripe").secure(true).header("Origin", ORIGIN))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        // Before the webhook lands this is denied by default. Afterwards Stripe must reject the missing signature.
        mvc.perform(post("/webhooks/stripe").secure(true).contentType("application/json").content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("CSRF_INVALID"));
    }

    @Test
    void onlyThePreviousTwentyRequestsToTheSameRouteAndSourceCount() throws Exception {
        for (int i = 0; i < 20; i++) {
            mvc.perform(write("/auth/register").content("{}")).andExpect(status().isBadRequest());
            mvc.perform(get("/auth/activate")).andExpect(status().isBadRequest());
            mvc.perform(write("/auth/refresh")).andExpect(status().isUnauthorized());
        }
        for (var request : java.util.List.of(write("/auth/register").content(REGISTER),
                get("/auth/activate"), write("/auth/refresh"))) {
            mvc.perform(request.header("X-Forwarded-For", "192.0.2.111"))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().exists("Retry-After"))
                    .andExpect(jsonPath("$.code").value("AUTH_RATE_LIMITED"));
        }
        verifyNoInteractions(sender);
        assertThat(db.queryForObject("SELECT count(*) FROM account", Integer.class)).isZero();
        mvc.perform(write("/auth/login").content(LOGIN)).andExpect(status().isUnauthorized());
        mvc.perform(write("/auth/register").content(REGISTER).with(r -> {
            r.setRemoteAddr("192.0.2.18");
            return r;
        })).andExpect(status().isCreated());
    }

    @Test
    void resendAndGoogleHaveIndependentSourceLimits(@Autowired AuthRedis quota) {
        String source = "test-" + UUID.randomUUID();
        for (var operation : java.util.List.of(AuthRedis.Operation.RESEND, AuthRedis.Operation.GOOGLE_START,
                AuthRedis.Operation.GOOGLE_EXCHANGE)) {
            for (int i = 0; i < 20; i++) quota.admit(operation, source);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> quota.admit(operation, source))
                    .isInstanceOfSatisfying(ApiException.class, error -> {
                        assertThat(error.status().value()).isEqualTo(429);
                        assertThat(error.code()).isEqualTo("AUTH_RATE_LIMITED");
                    });
        }
        quota.admit(AuthRedis.Operation.LOGIN, source);
        quota.admit(AuthRedis.Operation.REFRESH, source);
    }

    @Test
    void admissionFailureAndRateLimitLeaveRefreshUnspent() throws Exception {
        var session = signIn();
        String key = "refresh-source:127.0.0.1";
        // A wrong-type value makes Redis reject the sorted-set script before any SQL work.
        redis.opsForValue().set(key, "not-a-window");
        mvc.perform(write("/auth/refresh").cookie(session.cookie()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_DEPENDENCY_UNAVAILABLE"));
        redis.delete(key);
        for (int i = 0; i < 20; i++) {
            mvc.perform(write("/auth/refresh")).andExpect(status().isUnauthorized());
        }
        mvc.perform(write("/auth/refresh").cookie(session.cookie()))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("AUTH_RATE_LIMITED"));
        redis.delete(key);
        credentials(mvc.perform(write("/auth/refresh").cookie(session.cookie())));
    }

    @Test
    void refreshWithWrongOriginDoesNotSpendTheCookie() throws Exception {
        var session = signIn();
        mvc.perform(post("/auth/refresh").secure(true).cookie(session.cookie(), csrf)
                .header("X-XSRF-TOKEN", csrf.getValue()).header("Origin", "https://other.test"))
                .andExpect(status().isForbidden());
        credentials(mvc.perform(write("/auth/refresh").cookie(session.cookie())));
    }

    @Test
    void exactlyTwentyFourHoursIsAlreadyTooLateToActivate() throws Exception {
        register();
        var id = db.queryForObject("SELECT account_id FROM activation_token", UUID.class);
        var digest = db.queryForObject("SELECT token_hash FROM activation_token", byte[].class);
        var expiry = db.queryForObject("SELECT created_at + interval '24 hours' FROM activation_token",
                java.sql.Timestamp.class).toInstant();
        assertThat(identities.activate(id, digest, expiry)).isFalse();
        assertThat(db.queryForObject("SELECT status FROM account", String.class)).isEqualTo("PENDING_ACTIVATION");
    }

    @Test
    void rolledBackRotationAllowsAnExplicitRetryWithTheSameCookie() throws Exception {
        var session = signIn();
        doThrow(new DataAccessResourceFailureException("link failed")).doCallRealMethod()
                .when(identities).link(any(), any());

        mvc.perform(write("/auth/refresh").cookie(session.cookie()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_DEPENDENCY_UNAVAILABLE"))
                .andExpect(cookie().doesNotExist("__Host-rs-refresh"));
        assertThat(db.queryForObject("SELECT count(*) FROM refresh_token", Integer.class)).isOne();
        credentials(mvc.perform(write("/auth/refresh").cookie(session.cookie())));
    }

    @Test
    void lostCommitAcknowledgementMustNotInviteReuseOfTheSpentCookie() throws Exception {
        var session = signIn();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    throw new DataAccessResourceFailureException("commit acknowledgement lost");
                }
            });
            return null;
        }).when(identities).link(any(), any());

        mvc.perform(write("/auth/refresh").cookie(session.cookie()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("REFRESH_OUTCOME_UNKNOWN"))
                .andExpect(cookie().doesNotExist("__Host-rs-refresh"));
        assertThat(db.queryForObject("SELECT count(*) FROM refresh_token WHERE replaced_by_id IS NOT NULL",
                Integer.class)).isOne();
    }

    @org.junit.jupiter.api.Nested
    class Resend {
        static final String PATH = "/auth/activation/resend";
        static final String REQUEST = "{\"email\":\" Case@EXAMPLE.org \"}";

        void accepted() throws Exception {
            mvc.perform(write(PATH).content(REQUEST).header("Authorization", "Bearer stale"))
                    .andExpect(status().isAccepted()).andExpect(content().string(""));
        }

        void ageLink() {
            db.update("UPDATE activation_token SET created_at=now()-interval '61 seconds'");
        }

        int jobs() {
            return db.queryForObject("SELECT count(*) FROM core_outbox WHERE aggregate_type='ACTIVATION_TOKEN'",
                    Integer.class);
        }

        void due() {
            db.update("UPDATE core_outbox SET available_at=now() WHERE aggregate_type='ACTIVATION_TOKEN'");
        }

        @Test
        void unconfiguredSenderCannotReplaceAnExistingLinkOrRevealAnAccount() throws Exception {
            register();
            ageLink();
            doReturn(true).when(sender).deliveryUnconfigured();
            for (String email : java.util.List.of(REQUEST, REQUEST.replace("Case", "missing"))) {
                mvc.perform(write(PATH).content(email)).andExpect(status().isServiceUnavailable())
                        .andExpect(jsonPath("$.code").value("AUTH_DEPENDENCY_UNAVAILABLE"));
            }
            assertThat(jobs()).isZero();
            activate();
        }

        @Test
        void validatesEmailAndBothBrowserGuards() throws Exception {
            for (String invalid : java.util.List.of("", "{}", "{\"email\":\"bad\"}", "{\"email\":\"a@b\"}")) {
                mvc.perform(write(PATH).content(invalid)).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
            }
            mvc.perform(post(PATH).header("Origin", ORIGIN).contentType("application/json").content(REQUEST))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
            mvc.perform(post(PATH).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                    .header("Origin", "https://other.test").contentType("application/json").content(REQUEST))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
            assertThat(jobs()).isZero();
        }

        @Test
        void onlyTheExactResendPostIsPublic() throws Exception {
            mvc.perform(get(PATH).secure(true).header("Authorization", "Bearer stale"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
            mvc.perform(write(PATH + "/other").content(REQUEST).header("Authorization", "Bearer stale"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
            assertThat(jobs()).isZero();
        }

        @Test
        void sameBodylessAnswerForUnknownActiveAndGoogle() throws Exception {
            accepted();
            register();
            activate();
            ageLink();
            accepted();
            db.update("UPDATE account SET auth_method='SSO',password_hash=NULL,email_normalized='liv.parker@example.com'");
            mvc.perform(write(PATH).content("{\"email\":\"liv.parker@example.com\"}"))
                    .andExpect(status().isAccepted()).andExpect(content().string(""));
            assertThat(jobs()).isZero();
        }

        @Test
        void acceptsAnAddressAlreadyAcceptedByLocalRegistration() throws Exception {
            String email = "a".repeat(65) + "@example.org";
            mvc.perform(write("/auth/register").content(REGISTER.replace("Case@example.org", email)))
                    .andExpect(status().isCreated());
            ageLink();
            mvc.perform(write(PATH).content(REQUEST.replace("Case@EXAMPLE.org", email)))
                    .andExpect(status().isAccepted()).andExpect(content().string(""));
            assertThat(jobs()).isOne();
        }

        @Test
        void sourceWindowIsSeparateAndPrecedesAccountLookup() throws Exception {
            for (int i = 0; i < 20; i++) accepted();
            register();
            ageLink();
            mvc.perform(write(PATH).content(REQUEST)).andExpect(status().isTooManyRequests())
                    .andExpect(header().exists("Retry-After")).andExpect(jsonPath("$.code").value("AUTH_RATE_LIMITED"));
            assertThat(jobs()).isZero();
            activate();
        }

        @Test
        void registrationStartsCooldownAndDoesNotInvalidateTheFirstLink() throws Exception {
            register();
            accepted();
            assertThat(jobs()).isZero();
            activate();
        }

        @Test
        void concurrentResendsIssueOneNewLinkAndDeliveryCanOnlyActivateOnce() throws Exception {
            register();
            String old = activation.get();
            ageLink();
            var start = new java.util.concurrent.CountDownLatch(1);
            try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
                java.util.concurrent.Callable<Void> action = () -> { start.await(); accepted(); return null; };
                var a = pool.submit(action);
                var b = pool.submit(action);
                start.countDown();
                a.get();
                b.get();
            }
            assertThat(jobs()).isOne();
            assertThat(activation.get()).isEqualTo(old);
            assertThat(db.queryForObject("SELECT expires_at-created_at=interval '24 hours' FROM activation_token",
                    Boolean.class)).isTrue();
            mvc.perform(get("/auth/activate").param("token", old)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ACTIVATION_TOKEN_INVALID"));
            queue.deliverPending(3);
            assertThat(activation.get()).isNotEqualTo(old);
            assertThat(db.queryForObject("SELECT row_to_json(o)::text FROM core_outbox o WHERE aggregate_type='ACTIVATION_TOKEN'",
                    String.class)).doesNotContain(old, activation.get(), "case@example.org", "activationUrl");
            activate();
            mvc.perform(get("/auth/activate").param("token", activation.get())).andExpect(status().isBadRequest());
        }

        @Test
        void outboxFailureRollsBackTheNewLinkAndPreservesOldOne() throws Exception {
            register();
            ageLink();
            doThrow(new DataAccessResourceFailureException("outbox offline")).when(jobsDb).enqueue(any());
            mvc.perform(write(PATH).content(REQUEST)).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("AUTH_DEPENDENCY_UNAVAILABLE"));
            assertThat(jobs()).isZero();
            activate();
        }

        @Test
        void lostAcknowledgementAfterCommitStillReturnsAccepted() throws Exception {
            register();
            ageLink();
            doAnswer(call -> {
                call.callRealMethod();
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() {
                        throw new DataAccessResourceFailureException("acknowledgement lost");
                    }
                });
                return null;
            }).when(jobsDb).enqueue(any());
            accepted();
            accepted();
            assertThat(jobs()).isOne();
            queue.deliverPending(1);
            activate();
        }

        @Test
        void obsoleteAndExpiredJobsAreSkippedAndOtherOutboxRowsAreUntouched() throws Exception {
            register();
            ageLink();
            accepted();
            ageLink();
            accepted();
            db.update("UPDATE activation_token SET created_at=now()-interval '2 days',expires_at=now()");
            db.update("""
                    INSERT INTO core_outbox(aggregate_type,aggregate_key,aggregate_version,event_type,payload)
                    VALUES('NOTIFICATION','another',1,'SEND_EMAIL','{}')
                    """);
            clearInvocations(sender);
            queue.deliverPending(5);
            verifyNoInteractions(sender);
            assertThat(db.queryForObject("SELECT count(*) FROM core_outbox WHERE last_error='LINK_INACTIVE'",
                    Integer.class)).isEqualTo(2);
            assertThat(db.queryForObject("SELECT attempt_count FROM core_outbox WHERE aggregate_key='another'",
                    Integer.class)).isZero();
        }

        @Test
        void staleLeaseCannotAcknowledgeTheNextClaim() throws Exception {
            register();
            ageLink();
            accepted();
            var first = jobsDb.claim().orElseThrow();
            assertThat(jobsDb.claim()).isEmpty();
            due();
            var next = jobsDb.claim().orElseThrow();
            assertThat(jobsDb.finish(first, null)).isFalse();
            jobsDb.retry(first, 0);
            assertThat(db.queryForObject("""
                    SELECT count(*) FROM core_outbox WHERE delivered_at IS NULL AND available_at>now()
                        AND last_error IS NULL AND attempt_count=2
                    """, Integer.class)).isOne();
            assertThat(jobsDb.finish(next, null)).isTrue();
            assertThat(jobsDb.claim()).isEmpty();
        }

        @Test
        void retryUsesSameTokenWithoutStoringProviderDetails() throws Exception {
            register();
            ageLink();
            accepted();
            var first = new AtomicReference<String>();
            doAnswer(call -> {
                Map<String, String> data = call.getArgument(2);
                String url = data.get("activationUrl");
                if (first.getAndSet(url) == null) throw new IllegalStateException(url);
                activation.set(url.split("token=")[1]);
                return null;
            }).when(sender).send(anyString(), any(), anyMap());
            queue.deliverPending(1);
            assertThat(db.queryForObject("SELECT last_error FROM core_outbox", String.class))
                    .isEqualTo("DELIVERY_UNCONFIRMED");
            String original = first.get();
            due();
            queue.deliverPending(1);
            assertThat(first.get()).isEqualTo(original);
            assertThat(db.queryForObject("SELECT attempt_count FROM core_outbox WHERE delivered_at IS NOT NULL",
                    Integer.class)).isEqualTo(2);
            activate();
        }

        @Test
        @ExtendWith(OutputCaptureExtension.class)
        void failedFirstDeliveryCanBeRecoveredAndRetriesStopAfterFiveAttempts(CapturedOutput output) throws Exception {
            doThrow(new IllegalStateException("offline")).when(sender).send(anyString(), any(), anyMap());
            mvc.perform(write("/auth/register").content(REGISTER)).andExpect(status().isServiceUnavailable());
            ageLink();
            accepted();
            var messageId = db.queryForObject("SELECT message_id FROM core_outbox", UUID.class);
            var activationId = db.queryForObject("SELECT aggregate_key FROM core_outbox", String.class);
            clearInvocations(sender);
            doThrow(new IllegalStateException("private@example.invalid /activate?token=private-marker",
                    new IllegalArgumentException("provider-detail"))).when(sender).send(anyString(), any(), anyMap());
            for (int i = 1; i <= 6; i++) {
                due();
                queue.deliverPending(1);
                if (i < 5) assertThat(output).doesNotContain(messageId.toString());
            }
            assertThat(output.getAll())
                    .containsOnlyOnce("Activation email delivery unconfirmed for job " + messageId
                            + " after 5 attempts (IllegalStateException)")
                    .doesNotContain(activationId, "private@example.invalid", "private-marker", "provider-detail");
            verify(sender, times(5)).send(eq("case@example.org"), eq(EmailTemplate.ACCOUNT_ACTIVATION), anyMap());
            assertThat(db.queryForObject("SELECT attempt_count FROM core_outbox WHERE delivered_at IS NOT NULL",
                    Integer.class)).isEqualTo(5);
            ageLink();
            accepted();
            assertThat(jobs()).isEqualTo(2);
        }

        @Test
        @ExtendWith(OutputCaptureExtension.class)
        void lastExpiredLeaseWarnsWithoutSendingAgain(CapturedOutput output) throws Exception {
            register();
            ageLink();
            accepted();
            clearInvocations(sender);
            db.update("UPDATE core_outbox SET attempt_count=4");
            due();
            var last = jobsDb.claim().orElseThrow();
            due();
            queue.deliverPending(2);
            verifyNoInteractions(sender);
            assertThat(db.queryForObject("SELECT last_error FROM core_outbox WHERE delivered_at IS NOT NULL",
                    String.class)).isEqualTo("DELIVERY_UNCONFIRMED");
            assertThat(output.getAll()).containsOnlyOnce("Activation email delivery unconfirmed for job "
                    + last.messageId() + " after 5 attempts (last lease expired)");
        }

        @Test
        @ExtendWith(OutputCaptureExtension.class)
        void lateFifthFailureDoesNotReportAnotherWorkersOutcome(CapturedOutput output) throws Exception {
            register();
            ageLink();
            accepted();
            clearInvocations(sender);
            db.update("UPDATE core_outbox SET attempt_count=4");
            due();
            doAnswer(call -> {
                // A second worker closes the expired lease while the original send is still in flight.
                due();
                queue.deliverPending(1);
                throw new IllegalStateException("late SMTP reply");
            }).when(sender).send(anyString(), any(), anyMap());
            queue.deliverPending(1);
            verify(sender, times(1)).send(anyString(), any(), anyMap());
            assertThat(output.getAll()).containsOnlyOnce("Activation email delivery unconfirmed for job")
                    .contains("after 5 attempts (last lease expired)")
                    .doesNotContain("after 5 attempts (IllegalStateException)", "late SMTP reply");
        }
    }

    @Test
    void registrationValidatesTheLocalPartButLoginAcceptsExistingSeedAddresses() throws Exception {
        String seedAddress = "liv.parker@example.com";
        mvc.perform(write("/auth/register").content(REGISTER.replace("Case@example.org", seedAddress)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("email"));
        register();
        activate();
        db.update("UPDATE account SET email_normalized=?", seedAddress);
        credentials(mvc.perform(write("/auth/login").content(LOGIN.replace("case@example.org", seedAddress))));
    }

    @Test
    void localRegistrationRequiresActivationAndUniqueContactDetails() throws Exception {
        register();
        assertThat(db.queryForObject("SELECT password_hash FROM account", String.class)).startsWith("$argon2id$");
        mvc.perform(write("/auth/register").content(REGISTER)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
        mvc.perform(write("/auth/register").content(REGISTER.replace("Case@", "other@")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_PHONE"));
        mvc.perform(write("/auth/login").content(LOGIN)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_ACTIVATED"));
        activate();
        mvc.perform(get("/auth/activate").param("token", activation.get())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ACTIVATION_TOKEN_INVALID"));
        credentials(mvc.perform(write("/auth/login").content(
                LOGIN.replace("\"case@example.org\"", "\"912345678\",\"callingCode\":\"+84\""))));
    }

    @Test
    void expiredLinkCannotActivateAndWeakRegistrationIsRejected() throws Exception {
        for (String invalid : new String[]{REGISTER.replace("Test!pass1", "weak"),
                REGISTER.replace("Case@", "case+alias@"), REGISTER.replace("+84", "+999")}) {
            mvc.perform(write("/auth/register").content(invalid)).andExpect(status().isBadRequest());
        }
        register();
        db.update("UPDATE activation_token SET created_at=now()-interval '1 day', expires_at=now()");
        mvc.perform(get("/auth/activate").param("token", activation.get())).andExpect(status().isBadRequest());
        assertThat(db.queryForObject("SELECT status FROM account", String.class)).isEqualTo("PENDING_ACTIVATION");
    }

    @Test
    void browserNeedsOriginAndCsrfAndMustNotSubmitRefreshInJson() throws Exception {
        mvc.perform(post("/auth/login").header("Origin", ORIGIN)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post("/auth/login").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                .header("Origin", "https://foreign.test")).andExpect(status().isForbidden());
        mvc.perform(write("/auth/refresh").content("{\"refreshToken\":\"x\"}")).andExpect(status().isBadRequest());
        mvc.perform(get("/customers/me")).andExpect(status().isUnauthorized());
        // A guest reaches routing (404 before #80) or parameter validation (400 without dates).
        mvc.perform(get("/search")).andExpect(result ->
                assertThat(result.getResponse().getStatus()).isIn(404, 400));
    }

    @Test
    void sessionAndBearerAreBothRevokedOnLogout() throws Exception {
        var session = signIn();
        var access = tokens.verify(session.bearer());
        mvc.perform(write("/admin/events").header("Authorization", "Bearer " + session.bearer()))
                .andExpect(status().isForbidden()).andExpect(cookie().doesNotExist("XSRF-TOKEN"));
        mvc.perform(write("/auth/logout").cookie(session.cookie()).header("Authorization", "Bearer " + session.bearer()))
                .andExpect(status().isNoContent()).andExpect(cookie().maxAge("__Host-rs-refresh", 0));
        String key = "revoked:" + access.tokenId();
        assertThat(redis.getExpire(key)).isBetween(850L, 930L);
        redis.delete(key);
        mvc.perform(get("/customers/me").header("Authorization", "Bearer " + session.bearer()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
        bootstrap();
        mvc.perform(write("/auth/refresh").cookie(session.cookie())).andExpect(status().isUnauthorized());
    }

    @Test
    void replayRevokesOnlyThatSessionAndKeepsAbsoluteExpiry() throws Exception {
        var session = signIn();
        var other = auth.login(new Login("case@example.org", null, "Test!pass1"), "device-2");
        var next = credentials(mvc.perform(write("/auth/refresh").cookie(session.cookie())));
        assertThat(next.cookie().getValue()).isNotEqualTo(session.cookie().getValue());
        assertThat(tokens.verify(next.bearer()).user()).isEqualTo(tokens.verify(session.bearer()).user());
        mvc.perform(write("/auth/refresh").cookie(session.cookie())).andExpect(status().isUnauthorized());
        mvc.perform(write("/auth/refresh").cookie(next.cookie())).andExpect(status().isUnauthorized());
        assertThat(auth.refresh(other.cookie(), "127.0.0.1").body().role()).isEqualTo("CUSTOMER");
    }

    @Test
    void expiredLogoutCanRecoverOnlyWhenTheBrowserStillHasItsOwnFamily() throws Exception {
        var session = signIn();
        var other = auth.login(new Login("case@example.org", null, "Test!pass1"), "device-2");
        var claims = tokens.verify(session.bearer());
        var oldClock = java.time.Clock.offset(java.time.Clock.systemUTC(), java.time.Duration.ofMinutes(-20));
        String expired = new AccessTokens(keys, oldClock).issue(claims.user(), claims.version(),
                java.time.Instant.now().plusSeconds(3600)).value();
        mvc.perform(write("/auth/logout").cookie(new Cookie("__Host-rs-refresh", other.cookie()))
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"))
                .andExpect(cookie().doesNotExist("__Host-rs-refresh"));
        mvc.perform(write("/auth/logout").cookie(session.cookie()).header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCESS_TOKEN_EXPIRED"));
        mvc.perform(write("/auth/logout").cookie(new Cookie("__Host-rs-refresh", other.cookie()))
                        .header("Authorization", "Bearer " + session.bearer()))
                .andExpect(status().isNoContent()).andExpect(cookie().doesNotExist("__Host-rs-refresh"));
        assertThat(auth.refresh(other.cookie(), "127.0.0.1").body().role()).isEqualTo("CUSTOMER");
    }

    @Test
    void rejectsTamperedBearerAndChangedAccountVersion() throws Exception {
        var session = signIn();
        String jwe = session.bearer();
        int index = jwe.lastIndexOf('.') + 1;
        String broken = jwe.substring(0, index) + (jwe.charAt(index) == 'A' ? "B" : "A") + jwe.substring(index + 1);
        mvc.perform(get("/customers/me").header("Authorization", "Bearer " + broken))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCESS_TOKEN_INVALID"));
        db.update("UPDATE account SET auth_version = auth_version + 1");
        mvc.perform(get("/customers/me").header("Authorization", "Bearer " + jwe))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passportLimitMatchesMaskingAndRejectsAnOversizeValueBeforeSaving() throws Exception {
        // One supplementary character occupies two UTF-16 units but masks as one character.
        String limit = "A".repeat(27) + "\uD801\uDC00" + "1234";
        mvc.perform(write("/auth/register").content(REGISTER.replace("PX1234567", limit + "5")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("passportNumber"))
                .andExpect(jsonPath("$.details[0].issue").value("too_long"));
        assertThat(activation.get()).isNull();
        assertThat(db.queryForObject("SELECT count(*) FROM account", Integer.class)).isZero();

        mvc.perform(write("/auth/register").content(REGISTER.replace("PX1234567", limit)))
                .andExpect(status().isCreated());
        activate();
        var session = credentials(mvc.perform(write("/auth/login").content(LOGIN)));
        mvc.perform(get("/customers/me").header("Authorization", "Bearer " + session.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passportNumberMasked").value("•".repeat(28) + "1234"))
                .andExpect(jsonPath("$.passportNumber").doesNotExist());
    }

    @Test
    void onlyOwnerCanReadTheMaskedProfileAndChangePermittedFields() throws Exception {
        var session = signIn();
        String bearer = "Bearer " + session.bearer();
        mvc.perform(get("/customers/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("case@example.org"))
                .andExpect(jsonPath("$.passportNumberMasked").value("•••••4567"))
                .andExpect(jsonPath("$.passportNumber").doesNotExist())
                .andExpect(jsonPath("$.membershipTier").doesNotExist())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        for (String field : new String[]{"email", "customerId", "birthday", "role", "passportNumber", "avatarUrl"}) {
            change(bearer, "{\"" + field + "\":\"replacement\"}").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details[0].field").value(field))
                    .andExpect(jsonPath("$.details[0].issue").value("not_editable"));
        }
        change(bearer, "{\"phone\":null}").andExpect(status().isBadRequest());
        change(bearer, "{\"countryOfResidence\":\"ZZ\"}").andExpect(status().isBadRequest());
        change(bearer, "{}").andExpect(status().isOk());
        change(bearer, "{\"phone\":{\"callingCode\":\"+61\",\"number\":\"412345678\"}}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone.number").value("412345678"));
        mvc.perform(get("/customers/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.phone.callingCode").value("+61"));
        mvc.perform(get("/customers/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void profileMasksShortPassportsAndDistinguishesAbsentFromDamagedData() throws Exception {
        mvc.perform(write("/auth/register").content(REGISTER.replace("PX1234567", "1234")))
                .andExpect(status().isCreated());
        activate();
        String bearer = "Bearer " + credentials(mvc.perform(write("/auth/login").content(LOGIN))).bearer();
        mvc.perform(get("/customers/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.passportNumberMasked").value("••••"));
        db.update("UPDATE customer SET passport_ciphertext=NULL");
        mvc.perform(get("/customers/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.passportNumberMasked").hasJsonPath())
                .andExpect(jsonPath("$.passportNumberMasked").value(org.hamcrest.Matchers.nullValue()));
        db.update("UPDATE customer SET passport_ciphertext=?", new byte[]{1});
        mvc.perform(get("/customers/me").header("Authorization", bearer))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().stringValues("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("PROFILE_DEPENDENCY_UNAVAILABLE"));
    }

    @Test
    void failingToBuildTheResponseDoesNotUndoTheUpdate() throws Exception {
        String bearer = "Bearer " + signIn().bearer();
        db.update("UPDATE customer SET avatar_object_key='existing.jpg'");
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            throw SdkClientException.create("signing unavailable");
        }).when(avatars).signedUrl("existing.jpg");
        change(bearer, """
                {"phone":{"callingCode":"+84","number":"912345679"}}
                """).andExpect(status().isServiceUnavailable())
                .andExpect(header().stringValues("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("PROFILE_DEPENDENCY_UNAVAILABLE"));
        assertThat(db.queryForObject("SELECT phone_e164 FROM account", String.class)).isEqualTo("+84912345679");
    }

    @Test
    void unreadablePassportStillReportsFailureAfterThePhoneCommits() throws Exception {
        String bearer = "Bearer " + signIn().bearer();
        db.update("UPDATE customer SET passport_ciphertext=?", new byte[]{1});
        change(bearer, """
                {"phone":{"callingCode":"+84","number":"912345679"}}
                """).andExpect(status().isServiceUnavailable());
        assertThat(db.queryForObject("SELECT phone_e164 FROM account", String.class)).isEqualTo("+84912345679");
    }

    @Test
    void conflictingPhoneRollsBackCountryAndLeavesOtherCustomerUntouched() throws Exception {
        String bearer = "Bearer " + signIn().bearer();
        db.update("INSERT INTO country(country_code,name) VALUES('AU','Australia') ON CONFLICT DO NOTHING");
        db.update("""
                WITH a AS (
                  INSERT INTO account(email_normalized,calling_code,national_number,role,status,auth_method,activated_at)
                  VALUES ('second@example.org','+61','412345678','CUSTOMER','ACTIVE','SSO',now())
                  RETURNING account_id)
                INSERT INTO customer(customer_id,birthday,residence_country_code)
                SELECT account_id,'2000-01-01','AU' FROM a
                """);
        change(bearer, """
                {"countryOfResidence":"AU","phone":{"callingCode":"+61","number":"412345678"}}
                """).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_PHONE"));
        mvc.perform(get("/customers/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.countryOfResidence").value("VN"));
        change(bearer, "{\"countryOfResidence\":\"AU\"}").andExpect(jsonPath("$.countryOfResidence").value("AU"));
        assertThat(db.queryForObject("SELECT phone_e164 FROM account WHERE email_normalized='second@example.org'",
                String.class)).isEqualTo("+61412345678");
    }

    private ResultActions change(String bearer, String body) throws Exception {
        return mvc.perform(put("/customers/me").secure(true).header("Authorization", bearer).header("Origin", ORIGIN)
                .header("X-XSRF-TOKEN", csrf.getValue()).cookie(csrf).contentType("application/json").content(body));
    }

    private org.springframework.mock.web.MockPart pngFile() throws Exception {
        var image = new java.awt.image.BufferedImage(16, 20, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        var file = new org.springframework.mock.web.MockPart("file", "test.png", out.toByteArray());
        file.getHeaders().setContentType(org.springframework.http.MediaType.IMAGE_PNG);
        return file;
    }

    @Test
    void avatarRejectsOwnerOverrideAndFailedStoreKeepsPreviousObject() throws Exception {
        String bearer = "Bearer " + signIn().bearer();
        var file = pngFile();
        mvc.perform(write("/customers/me/avatar").header("Authorization", bearer).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(upload(bearer, new org.springframework.mock.web.MockPart("file", "empty.jpg", new byte[0])))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(upload(bearer, file).part(new org.springframework.mock.web.MockPart("customerId", new byte[]{1})))
                .andExpect(status().isBadRequest());
        mvc.perform(upload(bearer, file)).andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(org.hamcrest.Matchers.containsString("X-Amz-Expires=900")));
        String key = db.queryForObject("SELECT avatar_object_key FROM customer", String.class);
        assertThat(key).endsWith(".jpg").doesNotContain("test.png");
        clearInvocations(storage);
        when(storage.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenThrow(SdkClientException.create("PUT response lost"));
        mvc.perform(upload(bearer, file)).andExpect(status().isServiceUnavailable())
                .andExpect(header().stringValues("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("PROFILE_DEPENDENCY_UNAVAILABLE"));
        assertOnlyAttemptedUploadDiscarded(key);
    }

    @Test
    void twoConcurrentUploadsKeepOnlyTheCommittedWinner() throws Exception {
        String bearer = "Bearer " + signIn().bearer();
        db.update("UPDATE customer SET avatar_object_key='previous.jpg'");
        var bothStored = new java.util.concurrent.CyclicBarrier(2);
        when(storage.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenAnswer(call -> {
            bothStored.await(10, java.util.concurrent.TimeUnit.SECONDS);
            return null;
        });
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            java.util.concurrent.Callable<Integer> send = () ->
                    mvc.perform(upload(bearer, pngFile())).andReturn().getResponse().getStatus();
            var first = executor.submit(send);
            var second = executor.submit(send);
            assertThat(first.get()).isEqualTo(200);
            assertThat(second.get()).isEqualTo(200);
        }
        String winner = db.queryForObject("SELECT avatar_object_key FROM customer", String.class);
        var puts = ArgumentCaptor.forClass(PutObjectRequest.class);
        var deletes = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(storage, times(2)).putObject(puts.capture(), any(RequestBody.class));
        verify(storage, times(2)).deleteObject(deletes.capture());
        var keys = puts.getAllValues().stream().map(PutObjectRequest::key).toList();
        assertThat(keys).doesNotHaveDuplicates().contains(winner);
        var replaced = keys.stream().filter(key -> !key.equals(winner)).findFirst().orElseThrow();
        assertThat(deletes.getAllValues()).extracting(DeleteObjectRequest::key)
                .containsExactlyInAnyOrder("previous.jpg", replaced);
    }

    @Test
    void sqlRollbackRestoresPreviousAvatarAndDiscardsOnlyTheNewObject() throws Exception {
        String bearer = "Bearer " + signIn().bearer();
        db.update("UPDATE customer SET avatar_object_key='previous.jpg'");
        doAnswer(call -> {
            call.callRealMethod();
            throw new DataAccessResourceFailureException("failure after SQL write, before commit");
        }).when(profileRows).avatar(any(), anyString());
        mvc.perform(upload(bearer, pngFile())).andExpect(status().isServiceUnavailable())
                .andExpect(header().stringValues("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("PROFILE_DEPENDENCY_UNAVAILABLE"));
        assertOnlyAttemptedUploadDiscarded("previous.jpg");
    }

    private void assertOnlyAttemptedUploadDiscarded(String key) {
        assertThat(db.queryForObject("SELECT avatar_object_key FROM customer", String.class)).isEqualTo(key);
        var put = ArgumentCaptor.forClass(PutObjectRequest.class);
        var delete = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(storage).putObject(put.capture(), any(RequestBody.class));
        verify(storage).deleteObject(delete.capture());
        assertThat(put.getValue().overrideConfiguration().orElseThrow().apiCallTimeout())
                .contains(java.time.Duration.ofSeconds(5));
        assertThat(delete.getValue().key()).isEqualTo(put.getValue().key()).isNotEqualTo(key);
        assertThat(delete.getValue().bucket()).isEqualTo(put.getValue().bucket());
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(
            String bearer, org.springframework.mock.web.MockPart part) {
        var builder = multipart("/customers/me/avatar").part(part);
        builder.secure(true).header("Authorization", bearer).header("Origin", ORIGIN).cookie(csrf)
                .header("X-XSRF-TOKEN", csrf.getValue());
        return builder;
    }

    @Test
    void concurrentRefreshCanIssueAtMostOneSuccessor() throws Exception {
        String raw = signIn().cookie().getValue();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            java.util.concurrent.Callable<Integer> rotate = () -> {
                try {
                    auth.refresh(raw, "127.0.0.1");
                    return 200;
                } catch (ApiException e) {
                    return e.status().value();
                }
            };
            var first = executor.submit(rotate);
            var second = executor.submit(rotate);
            assertThat(java.util.List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 401);
        }
        assertThat(db.queryForObject("SELECT count(*) FROM refresh_token WHERE revoked_at IS NULL", Integer.class)).isZero();
    }

    @Test
    void lockoutCombinesEmailAndPhoneAndSourceLimitIsIndependent() throws Exception {
        register();
        activate();
        for (int i = 0; i < 5; i++) {
            String bad = i % 2 == 0 ? LOGIN.replace("Test!", "Wrong!") :
                    "{\"identifier\":\"912345678\",\"callingCode\":\"+84\",\"password\":\"wrong\"}";
            var response = mvc.perform(write("/auth/login").content(bad));
            if (i < 4) response.andExpect(status().isUnauthorized());
            else response.andExpect(status().isLocked()).andExpect(header().exists("Retry-After"));
        }
        mvc.perform(write("/auth/login").content(LOGIN)).andExpect(status().isLocked());
        for (int i = 0; i < 14; i++) mvc.perform(write("/auth/login").content(LOGIN)).andExpect(status().isLocked());
        mvc.perform(write("/auth/login").content(LOGIN)).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("LOGIN_RATE_LIMITED"));
    }
}
