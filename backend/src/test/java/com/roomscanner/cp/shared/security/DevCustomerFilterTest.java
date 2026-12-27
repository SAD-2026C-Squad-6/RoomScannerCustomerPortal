package com.roomscanner.cp.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class DevCustomerFilterTest {

    private final UUID customer = UUID.randomUUID();
    private final DevCustomerFilter filter = new DevCustomerFilter(() -> Optional.of(customer), new JsonMapper());

    @Test
    void supportsEachCustomerModuleWithoutCreatingASession() throws Exception {
        for (String route : new String[] {
                "GET /customers/me", "PUT /customers/me", "POST /customers/me/avatar",
                "GET /subscriptions/me", "POST /subscriptions", "GET /events", "GET /events/favorites",
                "POST /events/abc/favorite", "DELETE /events/abc/favorite", "GET /providers/abc/rating-stats",
                "GET /reviews/me", "POST /reviews", "PUT /reviews/abc", "DELETE /reviews/abc",
                "GET /bookings/me", "POST /orders", "GET /orders/abc", "POST /orders/abc/cancel",
                "POST /payments", "GET /notifications", "POST /notifications/abc/read"
        }) {
            String[] parts = route.split(" ");
            var request = new MockHttpServletRequest(parts[0], parts[1]);
            request.setCookies(new Cookie("XSRF-TOKEN", "test"));
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> {
                var http = (HttpServletRequest) req;
                assertThat(http.getUserPrincipal().getName()).isEqualTo(customer.toString());
                assertThat(http.getRemoteUser()).isEqualTo(customer.toString());
                assertThat(http.isUserInRole("CUSTOMER")).isTrue();
                assertThat(http.isUserInRole("ADMIN")).isFalse();
                assertThat(http.isUserInRole("PREMIUM")).isFalse();
                res.getWriter().write("ok");
            });
            assertThat(response.getContentAsString()).as(route).isEqualTo("ok");
            assertThat(request.getUserPrincipal()).isNull();
            assertThat(request.getSession(false)).isNull();
            assertThat(response.getCookies()).isEmpty();
        }
    }

    @Test
    void leavesExistingAuthAndSuppliedCredentialsAlone() throws Exception {
        unchanged(r -> r.setUserPrincipal(() -> "real-user"));
        unchanged(r -> r.addHeader("Authorization", "Bearer invalid"));
        unchanged(r -> r.addHeader("Authorization", ""));
        unchanged(r -> r.addHeader("X-Service-Auth", "partner"));
        unchanged(r -> r.addHeader("Upgrade", "websocket"));
        unchanged(r -> r.addHeader("Stripe-Signature", "signature"));
        for (String cookie : new String[] {"__Host-rs-refresh", "rs-refresh", "JSESSIONID"}) {
            unchanged(r -> r.setCookies(new Cookie(cookie, "invalid")));
        }
    }

    @Test
    void neverAddsIdentityOnOtherRoutesOrRemoteRequests() throws Exception {
        unchanged(r -> r.setRemoteAddr("192.0.2.1"));
        unchanged(r -> r.addHeader("Sec-Fetch-Site", "cross-site"));
        unchanged(r -> r.setMethod("DELETE"));
        for (String path : new String[] {"/auth/login", "/actuator/health", "/admin/events", "/countries",
                "/webhooks/stripe", "/booking-outcomes", "/ws/notifications", "/providers/abc/rooms",
                "/customers/other", "/orders/..", "/orders/a%2Fb", "/orders/a;b", "/unknown"}) {
            unchanged(r -> r.setRequestURI(path));
        }
    }

    @Test
    void databaseOutageStopsTheRequestWithoutLeakingSql() throws Exception {
        var failing = new DevCustomerFilter(() -> {
            throw new DataAccessResourceFailureException("database internals");
        }, new JsonMapper());
        var response = new MockHttpServletResponse();
        failing.doFilter(new MockHttpServletRequest("GET", "/customers/me"), response,
                (req, res) -> fail("Unexpected controller invocation"));
        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentAsString()).contains("DEV_CUSTOMER_UNAVAILABLE").doesNotContain("internals");
    }

    private void unchanged(Consumer<MockHttpServletRequest> setup) throws Exception {
        var request = new MockHttpServletRequest("GET", "/customers/me");
        setup.accept(request);
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            assertThat(req).isSameAs(request);
            res.getWriter().write("unchanged");
        });
        assertThat(response.getContentAsString()).isEqualTo("unchanged");
    }
}
