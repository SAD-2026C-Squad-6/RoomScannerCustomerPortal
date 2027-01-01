package com.roomscanner.cp.account.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.shared.security.AuthRedis;
import com.roomscanner.cp.account.dto.GoogleData.*;
import com.roomscanner.cp.account.repository.GoogleAccounts;
import com.roomscanner.cp.account.repository.GoogleFlows;
import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.error.ApiException;
import jakarta.servlet.http.Cookie;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {"cp.auth.origin=https://portal.test","CP_GOOGLE_CLIENT_ID=client",
        "CP_GOOGLE_CLIENT_SECRET=test-only","cp.google.cleanup-enabled=true",
        "cp.notifications.activation-enabled=true"})
@ActiveProfiles({"test", "google"})
@Import(TestcontainersConfiguration.class)
class GoogleFlowTest {
    static final String ORIGIN = "https://portal.test";
    static final String PATH = "/auth/sso/google";
    static final String BINDING = "__Host-rs-sso";
    static final String RESULT = ORIGIN + "/auth/sso/result?";
    static final Identity VERIFIED = new Identity("sub-1","Minh+demo@example.org",true);
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withCommand("redis-server", "--requirepass","test-only").withExposedPorts(6379);
    static final byte[] KEY = new byte[32];

    @DynamicPropertySource
    static void setupRedis(DynamicPropertyRegistry r) {
        REDIS.start();
        r.add("cp.redis.auth.host", REDIS::getHost);
        r.add("cp.redis.auth.port", REDIS::getFirstMappedPort);
        r.add("cp.redis.auth.password", () -> "test-only");
        new java.security.SecureRandom().nextBytes(KEY);
        r.add("cp.auth.access-key", () -> Base64.getEncoder().encodeToString(KEY));
        byte[] passport = new byte[32];
        new java.security.SecureRandom().nextBytes(passport);
        r.add("cp.auth.passport-key", () -> Base64.getEncoder().encodeToString(passport));
    }

    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy filters;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired GoogleInternalApi service;
    @MockitoBean(name = "notificationActivationTimer") Object activationTimer;
    @MockitoBean EmailSender sender;
    @MockitoSpyBean AuthRedis quotaSpy;
    @Autowired PendingRegistrationCleanup cleanup;
    @Autowired @Qualifier(RedisConfig.AUTH) StringRedisTemplate redis;
    @MockitoSpyBean GoogleProvider provider;
    @MockitoSpyBean GoogleFlows flows;
    @MockitoSpyBean GoogleAccounts accounts;
    MockMvc mvc;
    Cookie csrf;

    @BeforeEach
    void setup() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filters).build();
        db.execute("TRUNCATE account CASCADE");
        db.update("INSERT INTO country(country_code,name) VALUES('VN','Vietnam') ON CONFLICT DO NOTHING");
        redis.delete(redis.keys("*"));
        doReturn(VERIFIED).when(provider).exchange(anyString(), any());
        csrf = mvc.perform(get("/auth/csrf").secure(true)).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    @Test
    void exchangeCapacityIsCheckedBeforeConsumingTheTicket(@Autowired AuthRedis quota) throws Exception {
        String source = "127.0.0.1";
        for (int i = 0; i < 20; i++) {
            quota.admit(AuthRedis.Operation.RESEND, source);
            quota.admit(AuthRedis.Operation.GOOGLE_EXCHANGE, source);
            quota.admit(AuthRedis.Operation.LOGIN, source);
        }
        var flow = begin();
        String body = form(query(callback(flow), "ticket"), "912345678");
        mvc.perform(exchange("register", flow.binding(), body))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("AUTH_RATE_LIMITED"))
                .andExpect(header().exists("Retry-After"));
        assertThat(db.queryForObject("SELECT count(*) FROM account", Integer.class)).isZero();
        // Simulate expiry of just the exchange window on the test Redis instance.
        assertThat(redis.delete("google_exchange-source:" + source)).isTrue();
        mvc.perform(exchange("register", flow.binding(), body)).andExpect(status().isCreated());
        mvc.perform(exchange("register", flow.binding(), body)).andExpect(status().isUnauthorized());
    }

    record Flow(String state, Cookie binding) {}
    String query(String url, String key) {
        return Arrays.stream(URI.create(url).getRawQuery().split("&")).filter(p -> p.startsWith(key+"="))
                .map(p -> URLDecoder.decode(p.substring(key.length()+1),StandardCharsets.UTF_8))
                .findFirst().orElseThrow();
    }

    Flow begin() throws Exception {
        var response = mvc.perform(get(PATH).secure(true).header("Authorization","Bearer stale")).andExpect(status().isFound())
                .andExpect(header().string("Referrer-Policy","no-referrer")).andReturn().getResponse();
        String destination = response.getRedirectedUrl();
        assertThat(destination).startsWith("https://accounts.google.com/o/oauth2/v2/auth?");
        assertThat(query(destination,"redirect_uri")).isEqualTo(ORIGIN+"/api/auth/sso/google/callback");
        assertThat(query(destination,"code_challenge_method")).isEqualTo("S256");
        assertThat(query(destination,"scope")).isEqualTo("openid email profile");
        assertThat(destination).doesNotContain("code_verifier","client_secret");
        String state = query(destination,"state");
        var binding = response.getCookie(BINDING);
        assertThat(binding.getSecure() && binding.isHttpOnly()).isTrue();
        assertThat(binding.getMaxAge()).isEqualTo(600);
        var stored = redis.keys("sso-state:*");
        assertThat(stored).noneMatch(k -> k.endsWith(state));
        return new Flow(state,binding);
    }

    String callback(Flow flow) throws Exception {
        return mvc.perform(get(PATH+"/callback").secure(true).header("Authorization","Bearer stale").param("state",flow.state())
                .param("code","fake").cookie(flow.binding())).andExpect(status().isFound())
                .andReturn().getResponse().getRedirectedUrl();
    }

    MockHttpServletRequestBuilder exchange(String action, Cookie binding, String body) {
        return post("/auth/sso/"+action).secure(true).header("Authorization","Bearer stale").cookie(csrf,binding).header("Origin",ORIGIN)
                .header("X-XSRF-TOKEN",csrf.getValue()).contentType("application/json").content(body);
    }

    String form(String ticket, String number) {
        return """
                {"ticket":"%s","phone":{"callingCode":"+84","number":"%s"},
                 "countryOfResidence":"VN","birthday":"1998-04-03"}
                """.formatted(ticket,number);
    }

    String loginBody(String ticket) { return "{\"ticket\":\""+ticket+"\"}"; }

    @Test
    void wrongBrowserDoesNotBurnStateButCancellationDoes() throws Exception {
        var flow = begin();
        assertThat(callback(new Flow(flow.state(),new Cookie(BINDING,"x".repeat(43))))).isEqualTo(RESULT+"error=SSO_FAILED");
        assertThat(callback(flow)).contains("next=REGISTER");
        assertThat(callback(flow)).isEqualTo(RESULT+"error=SSO_FAILED");
        var second = begin();
        mvc.perform(get(PATH+"/callback").param("state",second.state()).param("error","private-error")
                .cookie(second.binding())).andExpect(redirectedUrl(RESULT+"error=SSO_FAILED"));
        assertThat(callback(second)).isEqualTo(RESULT+"error=SSO_FAILED");
        verify(provider,times(1)).exchange(anyString(),any());
    }

    @Test
    void quotaStorageFailureIsAnSsoFailureAndDoesNotConsumeTicket() throws Exception {
        var flow = begin();
        String body = form(query(callback(flow), "ticket"), "912345678");
        doThrow(new com.roomscanner.cp.shared.error.ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                "AUTH_DEPENDENCY_UNAVAILABLE", "No Redis")).doCallRealMethod()
                .when(quotaSpy).admit(eq(AuthRedis.Operation.GOOGLE_EXCHANGE), anyString());
        mvc.perform(exchange("register", flow.binding(), body)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SSO_UNAVAILABLE"));
        mvc.perform(exchange("register", flow.binding(), body)).andExpect(status().isCreated());
    }

    @Test
    void aStaleCookieCannotTrapAnAccountWithoutRefreshAccess() throws Exception {
        var flow = begin();
        String body = form(query(callback(flow), "ticket"), "912345678");
        var result = mvc.perform(exchange("register", flow.binding(), body))
                .andExpect(status().isCreated()).andReturn().getResponse();
        String raw = result.getHeaders("Set-Cookie").stream().filter(s -> s.startsWith("__Host-rs-refresh="))
                .map(s -> HttpCookie.parse(s).getFirst().getValue()).findFirst().orElseThrow();
        var cookie = new Cookie("__Host-rs-refresh", raw);
        mvc.perform(get(PATH).cookie(cookie)).andExpect(redirectedUrl(RESULT + "error=SSO_ACCOUNT_CONFLICT"));
        db.update("UPDATE account SET status='DISABLED'");
        mvc.perform(get(PATH).cookie(cookie)).andExpect(redirectedUrlPattern("https://accounts.google.com/**"));
        db.update("UPDATE account SET status='ACTIVE'");
        db.update("DELETE FROM sso_identity");
        mvc.perform(get(PATH).cookie(cookie)).andExpect(redirectedUrlPattern("https://accounts.google.com/**"));
    }

    @Test
    void activationResendDoesNotIssueALocalLinkForAGoogleCustomer() throws Exception {
        int queued = activationJobs();
        var flow = begin();
        String ticket = query(callback(flow), "ticket");
        mvc.perform(exchange("register", flow.binding(), form(ticket, "912345678")))
                .andExpect(status().isCreated());

        // A separate signed-out browser knows the address. The response must not reveal its provider.
        var guest = mvc.perform(get("/auth/csrf").secure(true)).andReturn().getResponse().getCookie("XSRF-TOKEN");
        mvc.perform(post("/auth/activation/resend").secure(true).cookie(guest)
                        .header("Origin", ORIGIN).header("X-XSRF-TOKEN", guest.getValue())
                        .contentType("application/json").content("{\"email\":\"Minh+demo@example.org\"}"))
                .andExpect(status().isAccepted()).andExpect(content().string(""));
        assertThat(db.queryForObject("SELECT count(*) FROM activation_token", Integer.class)).isZero();
        assertThat(activationJobs()).isEqualTo(queued);
    }

    private int activationJobs() {
        return db.queryForObject("SELECT count(*) FROM core_outbox WHERE aggregate_type='ACTIVATION_TOKEN'",
                Integer.class);
    }

    @Test
    void signupThenLoginAndRotationRetainProviderSubject() throws Exception {
        var flow = begin();
        String ticket = query(callback(flow),"ticket");
        String body = form(ticket,"912345678");
        mvc.perform(post("/auth/sso/register").header("Origin",ORIGIN).cookie(flow.binding())
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(exchange("session",flow.binding(),loginBody(ticket))).andExpect(status().isUnauthorized());
        mvc.perform(exchange("register",new Cookie(BINDING,"a".repeat(43)),body)).andExpect(status().isUnauthorized());
        var result = mvc.perform(exchange("register",flow.binding(),body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.authMethod").value("SSO")).andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.refreshToken").doesNotExist()).andReturn().getResponse();
        assertThat(db.queryForObject("SELECT email_normalized FROM account WHERE password_hash IS NULL",String.class))
                .isEqualTo("minh+demo@example.org");
        assertThat(db.queryForObject("SELECT count(*) FROM activation_token",Integer.class)).isZero();
        mvc.perform(exchange("register",flow.binding(),body)).andExpect(status().isUnauthorized());
        String refresh = result.getHeaders("Set-Cookie").stream().filter(s -> s.startsWith("__Host-rs-refresh="))
                .map(s -> HttpCookie.parse(s).getFirst().getValue()).findFirst().orElseThrow();
        var cookie = new Cookie("__Host-rs-refresh",refresh);
        mvc.perform(get(PATH).cookie(cookie)).andExpect(redirectedUrl(RESULT+"error=SSO_ACCOUNT_CONFLICT"));
        var rotated = mvc.perform(post("/auth/refresh").header("Origin",ORIGIN).cookie(cookie,csrf)
                .header("X-XSRF-TOKEN",csrf.getValue())).andExpect(status().isOk()).andReturn().getResponse();
        for (var response : List.of(result,rotated)) {
            var jwt = EncryptedJWT.parse(json.readTree(response.getContentAsString()).get("accessToken").asString());
            jwt.decrypt(new DirectDecrypter(new SecretKeySpec(KEY,"AES")));
            assertThat(jwt.getJWTClaimsSet().getStringClaim("provider_subject")).isEqualTo("sub-1");
            assertThat(jwt.getJWTClaimsSet().getStringClaim("provider")).isEqualTo("GOOGLE");
        }
        doReturn(new Identity("sub-1","other@example.org",true)).when(provider).exchange(anyString(),any());
        var login = begin();
        String destination = callback(login);
        assertThat(query(destination,"next")).isEqualTo("LOGIN");
        var input = loginBody(query(destination,"ticket"));
        mvc.perform(exchange("session",login.binding(),input)).andExpect(status().isOk());
        mvc.perform(exchange("session",login.binding(),input)).andExpect(status().isUnauthorized());
    }

    @Test
    void disabledAccountAndIdentityRemovedBetweenCallbackAndExchangeCannotLogin() throws Exception {
        var first = begin();
        String body = form(query(callback(first),"ticket"),"912345678");
        mvc.perform(exchange("register",first.binding(),body)).andExpect(status().isCreated());
        var disabled = begin();
        String signIn = loginBody(query(callback(disabled),"ticket"));
        db.update("UPDATE account SET status='DISABLED'");
        mvc.perform(exchange("session",disabled.binding(),signIn)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SSO_ACCOUNT_UNAVAILABLE"));
        db.update("UPDATE account SET status='ACTIVE'");
        var removed = begin();
        signIn = loginBody(query(callback(removed),"ticket"));
        db.update("DELETE FROM sso_identity");
        mvc.perform(exchange("session",removed.binding(),signIn)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SSO_NOT_REGISTERED"));
        assertThat(db.queryForObject("SELECT count(*) FROM refresh_token",Integer.class)).isOne();
    }

    @Test
    void validTicketConsumedBeforeDatabasePhoneCollisionMustBeReplaced() throws Exception {
        local();
        var flow = begin();
        String input = form(query(callback(flow),"ticket"),"912345678");
        doReturn(false).when(accounts).phoneTaken("+84912345678");
        mvc.perform(exchange("register",flow.binding(),input)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.details[0].issue").value("restart_sso"));
        mvc.perform(exchange("register",flow.binding(),input)).andExpect(status().isUnauthorized());
        assertThat(db.queryForObject("SELECT count(*) FROM sso_identity",Integer.class)).isZero();
    }

    void local() {
        db.update("""
                INSERT INTO account(email_normalized,calling_code,national_number,password_hash,role,auth_method,status)
                VALUES ('local@example.org','+84','912345678','$argon2id$test','CUSTOMER','LOCAL','PENDING_ACTIVATION')
                """);
        db.update("INSERT INTO customer(customer_id,residence_country_code,birthday) SELECT account_id,'VN','1998-01-01' FROM account");
    }

    @Test
    void neverLinkByEmailAndAllowPhoneCorrectionOnlyOnALiveTicket() throws Exception {
        local();
        doReturn(new Identity("sub-2","local@example.org",true)).when(provider).exchange(anyString(),any());
        assertThat(callback(begin())).isEqualTo(RESULT+"error=SSO_ACCOUNT_CONFLICT");
        doReturn(new Identity("sub-2","other@example.org",false)).when(provider).exchange(anyString(),any());
        assertThat(callback(begin())).isEqualTo(RESULT+"error=SSO_FAILED");
        doReturn(VERIFIED).when(provider).exchange(anyString(),any());
        var flow = begin();
        var ticket = query(callback(flow),"ticket");
        var key = redis.keys("sso-ticket:*").iterator().next();
        redis.expire(key,Duration.ofSeconds(120));
        mvc.perform(exchange("register",flow.binding(),form(ticket,"912345678")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.details[0].issue").value("already_registered"));
        assertThat(redis.getExpire(key)).isBetween(1L,120L);
        mvc.perform(exchange("register",flow.binding(),form(ticket,"923456789"))).andExpect(status().isCreated());
        assertThat(redis.hasKey(key)).isFalse();
    }

    @Test
    void onlyOneConcurrentRegistrationWins() throws Exception {
        var flow = begin();
        var input = json.readValue(form(query(callback(flow),"ticket"),"912345678"),Signup.class);
        Callable<String> run = () -> {
            try {
                service.register(input,flow.binding().getValue(),"test");
                return "OK";
            } catch (ApiException error) { return error.code(); }
        };
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = pool.submit(run);
            var b = pool.submit(run);
            assertThat(List.of(a.get(10,TimeUnit.SECONDS),b.get(10,TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("OK","SSO_TICKET_INVALID");
        }
        assertThat(db.queryForObject("SELECT count(*) FROM refresh_token",Integer.class)).isOne();
    }

    @Test
    void postConsumeFailureRollsBackAndRequiresRestart() throws Exception {
        var flow = begin();
        var body = form(query(callback(flow),"ticket"),"912345678");
        doThrow(new DataAccessResourceFailureException("test")).when(accounts).link(any(),any(),any());
        mvc.perform(exchange("register",flow.binding(),body)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SSO_UNAVAILABLE"));
        mvc.perform(exchange("register",flow.binding(),body)).andExpect(status().isUnauthorized());
        assertThat(db.queryForObject("SELECT count(*) FROM account",Integer.class)).isZero();
    }

    @Test
    void failedStateStorageDoesNotStartProviderLogin() throws Exception {
        doThrow(new DataAccessResourceFailureException("test")).when(flows).start(any(),any(),any());
        mvc.perform(get(PATH)).andExpect(redirectedUrl(RESULT+"error=SSO_UNAVAILABLE"));
    }

    @Test
    void retainedFirstPageDoesNotHideExpiredRegistrations() {
        db.update("""
                INSERT INTO account(account_id,email_normalized,calling_code,national_number,password_hash,role,auth_method,status)
                SELECT ('00000000-0000-4000-8000-'||lpad(i::text,12,'0'))::uuid, i||'@example.org','+84',
                       i::text,'$argon2id$test','CUSTOMER','LOCAL','PENDING_ACTIVATION' FROM generate_series(1,101) i
                """);
        db.update("""
                INSERT INTO activation_token(account_id,token_hash,created_at,expires_at)
                SELECT account_id,sha256(uuid_send(account_id)),now()-interval '2 days',now()-interval '1 day' FROM account
                """);
        db.execute("CREATE TABLE retained(owner_id uuid REFERENCES account)");
        try {
            db.update("INSERT INTO retained SELECT account_id FROM account ORDER BY account_id LIMIT 100");
            cleanup.run();
            assertThat(db.queryForObject("SELECT count(*) FROM account",Integer.class)).isEqualTo(100);
            assertThat(db.queryForObject("SELECT count(*) FROM account WHERE national_number='101'",Integer.class)).isZero();
        } finally {
            db.execute("DROP TABLE retained");
        }
    }

    @Test
    void cleanupPreservesNoLinkAndLiveLinkAndSkipsReferencingHistory() {
        local();
        cleanup.run();
        assertThat(db.queryForObject("SELECT count(*) FROM account",Integer.class)).isOne();
        db.update("""
                INSERT INTO activation_token(account_id,token_hash,created_at,expires_at)
                SELECT account_id,decode(repeat('aa',32),'hex'),now()-interval '2 days',now()-interval '1 day' FROM account
                """);
        db.update("""
                INSERT INTO activation_token(account_id,token_hash,expires_at)
                SELECT account_id,decode(repeat('bb',32),'hex'),now()+interval '1 day' FROM account
                """);
        cleanup.run();
        assertThat(db.queryForObject("SELECT count(*) FROM account",Integer.class)).isOne();
        db.update("DELETE FROM activation_token WHERE expires_at>now()");
        db.execute("CREATE TABLE other_business(owner_id uuid REFERENCES customer)");
        try {
            db.update("INSERT INTO other_business SELECT customer_id FROM customer");
            cleanup.run();
            assertThat(db.queryForObject("SELECT count(*) FROM activation_token",Integer.class)).isOne();
        } finally {
            db.execute("DROP TABLE other_business");
        }
        cleanup.run();
        assertThat(db.queryForObject("SELECT count(*) FROM account",Integer.class)).isZero();
    }
}
