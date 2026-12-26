package com.roomscanner.cp.shared.security;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.ObjectMapper;

/**
 * A browser signed in as a seeded customer (#30, password in docs/data/32-seed-data-plan.md §1), going through the
 * whole security chain: real login, Bearer token, the CSRF cookie and header, and the allowed Origin.
 */
public final class SeedBrowser {

    public static final String PASSWORD = "Str0ng!pass";
    /** {@code cp.auth.origin} when no CP_BROWSER_ORIGIN is set. */
    public static final String ORIGIN = "http://localhost:5173";

    /** A throwaway auth Redis for these tests (as in AuthFlowTest), never the one on localhost:6379. */
    private static final GenericContainer<?> AUTH_REDIS = new GenericContainer<>("redis:7-alpine")
            .withCommand("redis-server", "--requirepass", "test-only").withExposedPorts(6379);

    /** Call from the test's {@code @DynamicPropertySource}. */
    public static void useTestRedis(DynamicPropertyRegistry properties) {
        AUTH_REDIS.start();
        properties.add("cp.redis.auth.host", AUTH_REDIS::getHost);
        properties.add("cp.redis.auth.port", AUTH_REDIS::getFirstMappedPort);
        properties.add("cp.redis.auth.password", () -> "test-only");
    }

    private final Cookie csrf;
    private final String bearer;

    private SeedBrowser(Cookie csrf, String bearer) {
        this.csrf = csrf;
        this.bearer = bearer;
    }

    /** A browser that has fetched its CSRF cookie but has not signed in. */
    public static SeedBrowser anonymous(MockMvc mvc) throws Exception {
        return new SeedBrowser(csrfCookie(mvc), null);
    }

    /** Signs in with the seed password. Clears the login limit for this test client first. */
    public static SeedBrowser signIn(MockMvc mvc, StringRedisTemplate authRedis, ObjectMapper json, String email)
            throws Exception {
        authRedis.delete("login-source:127.0.0.1");
        Cookie csrf = csrfCookie(mvc);
        String body = mvc.perform(MockMvcRequestBuilders.post("/auth/login").header("Origin", ORIGIN).cookie(csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // Login rotates CSRF, so the next write needs a fresh cookie.
        return new SeedBrowser(csrfCookie(mvc), json.readTree(body).get("accessToken").asString());
    }

    /** A read, signed in when this browser is. */
    public MockHttpServletRequestBuilder get(String path) {
        return signed(MockMvcRequestBuilders.get(path));
    }

    /** A write as the frontend sends it: Origin, the CSRF cookie and the same value in the header. */
    public MockHttpServletRequestBuilder post(String path) {
        return signed(MockMvcRequestBuilders.post(path))
                .header("Origin", ORIGIN).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                .contentType(MediaType.APPLICATION_JSON);
    }

    /** The same write without the CSRF header, to tell the CSRF 403 from the sign-in 401. */
    public MockHttpServletRequestBuilder postWithoutCsrf(String path) {
        return signed(MockMvcRequestBuilders.post(path))
                .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON);
    }

    private MockHttpServletRequestBuilder signed(MockHttpServletRequestBuilder request) {
        return bearer == null ? request : request.header("Authorization", "Bearer " + bearer);
    }

    private static Cookie csrfCookie(MockMvc mvc) throws Exception {
        return Objects.requireNonNull(mvc.perform(MockMvcRequestBuilders.get("/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN"), "no XSRF-TOKEN cookie");
    }
}
