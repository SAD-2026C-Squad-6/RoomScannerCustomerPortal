package com.roomscanner.cp.search.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.shared.security.LoginSource;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/** The speed limit, with a limit of 3 and a clock the test moves by hand. */
class GuestThrottleFilterTest {

    /** A clock that stands still until the test moves it. */
    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2027-01-10T09:00:10Z"); // 50 s left in this minute

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private static final String NGINX = "127.0.0.1"; // plays the trusted proxy

    private final TestClock clock = new TestClock();
    private final GuestThrottleFilter filter =
            new GuestThrottleFilter(3, JsonMapper.builder().build(), new LoginSource(NGINX), clock);

    @Test
    void callsUpToTheLimitPassAndTheNextIsRefused() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(call("/search", "10.0.0.1").getStatus()).isEqualTo(200);
        }

        MockHttpServletResponse refused = call("/search", "10.0.0.1");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("50");
        assertThat(refused.getContentAsString()).contains("\"code\":\"SEARCH_RATE_LIMITED\"");
    }

    @Test
    void theThreePathsShareOneCount() throws Exception {
        call("/cities", "10.0.0.1");
        call("/search", "10.0.0.1");
        call("/providers/prov-1/rooms", "10.0.0.1");

        assertThat(call("/cities", "10.0.0.1").getStatus()).isEqualTo(429);
    }

    @Test
    void aNewMinuteStartsTheCountAgain() throws Exception {
        for (int i = 0; i < 4; i++) {
            call("/search", "10.0.0.1");
        }
        clock.now = clock.now.plusSeconds(60);

        assertThat(call("/search", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void anotherAddressHasItsOwnCount() throws Exception {
        for (int i = 0; i < 4; i++) {
            call("/search", "10.0.0.1");
        }

        assertThat(call("/search", "10.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void twoVisitorsBehindNginxHaveTheirOwnCounts() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(callForwarded(NGINX, "203.0.113.1").getStatus()).isEqualTo(200);
        }

        assertThat(callForwarded(NGINX, "203.0.113.1").getStatus()).isEqualTo(429);
        assertThat(callForwarded(NGINX, "203.0.113.2").getStatus()).isEqualTo(200);
    }

    @Test
    void aDirectCallerCannotGetANewCountWithAMadeUpAddress() throws Exception {
        for (int i = 1; i <= 3; i++) {
            assertThat(callForwarded("198.51.100.7", "203.0.113." + i).getStatus()).isEqualTo(200);
        }

        assertThat(callForwarded("198.51.100.7", "203.0.113.4").getStatus()).isEqualTo(429);
    }

    @Test
    void otherPathsAreNotCounted() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(call("/providers/prov-1/rating-stats", "10.0.0.1").getStatus()).isEqualTo(200);
            assertThat(call("/countries", "10.0.0.1").getStatus()).isEqualTo(200);
        }

        assertThat(call("/search", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void anEncodedPathIsCountedToo() throws Exception {
        for (int i = 0; i < 3; i++) {
            call("/search", "10.0.0.1");
        }

        // "/%73earch" is "/search" with the "s" encoded; the server decodes it before Spring picks the controller.
        assertThat(call("/%73earch", "/search", "10.0.0.1").getStatus()).isEqualTo(429);
    }

    private MockHttpServletResponse call(String path, String address) throws Exception {
        return call(path, path, address);
    }

    /** A search that arrives from {@code peer} and says in X-Forwarded-For that it is for {@code visitor}. */
    private MockHttpServletResponse callForwarded(String peer, String visitor) throws Exception {
        MockHttpServletRequest request = request("/search", "/search", peer);
        request.addHeader("X-Forwarded-For", visitor);
        return send(request);
    }

    /** A call as the server hands it on: the raw URI as sent, and the decoded path as the servlet path. */
    private MockHttpServletResponse call(String rawUri, String decodedPath, String address) throws Exception {
        return send(request(rawUri, decodedPath, address));
    }

    private static MockHttpServletRequest request(String rawUri, String decodedPath, String address) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", rawUri);
        request.setServletPath(decodedPath);
        request.setRemoteAddr(address);
        return request;
    }

    private MockHttpServletResponse send(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
