package com.roomscanner.cp.shared.security;

import com.roomscanner.cp.account.api.DevCustomerLookup;
import com.roomscanner.cp.shared.error.ErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.Principal;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/** Temporary adapter for the customer HTTP routes in #40. Never issues a token or creates a session. */
final class DevCustomerFilter extends OncePerRequestFilter {

    private static final Set<String> SESSION_COOKIES = Set.of("__Host-rs-refresh", "rs-refresh", "rs-refresh-dev", "JSESSIONID");
    // Only contracted customer routes qualify. Variable segments are single, unencoded IDs.
    private static final String ID = "[a-zA-Z0-9_-]+";
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");
    private static final Pattern GET = Pattern.compile(
            "/(customers/me|subscriptions/me|events(/favorites)?|reviews/me|bookings/me|orders/" + ID
                    + "|notifications|providers/" + ID + "/rating-stats)");
    private static final Pattern POST = Pattern.compile(
            "/(customers/me/avatar|subscriptions|events/" + ID + "/favorite|reviews|orders|orders/" + ID + "/cancel"
                    + "|payments|notifications/" + ID + "/read)");
    private static final Pattern PUT = Pattern.compile("/(customers/me|reviews/" + ID + ")");
    private static final Pattern DELETE = Pattern.compile("/(events/" + ID + "/favorite|reviews/" + ID + ")");

    private final DevCustomerLookup customers;
    private final ObjectMapper mapper;

    DevCustomerFilter(DevCustomerLookup customers, ObjectMapper mapper) {
        this.customers = customers;
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!LOOPBACK.contains(request.getRemoteAddr()) || "cross-site".equals(request.getHeader("Sec-Fetch-Site"))) {
            return true;
        }
        if (request.getUserPrincipal() != null || request.getHeader("Authorization") != null
                || request.getHeader("X-Service-Auth") != null || request.getHeader("Stripe-Signature") != null
                || request.getHeader("Upgrade") != null || hasSessionCookie(request)) {
            return true;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !switch (request.getMethod()) {
            case "GET" -> GET.matcher(path).matches();
            case "POST" -> POST.matcher(path).matches();
            case "PUT" -> PUT.matcher(path).matches();
            case "DELETE" -> DELETE.matcher(path).matches();
            default -> false;
        };
    }

    private static boolean hasSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        return cookies != null && Arrays.stream(cookies).anyMatch(c -> SESSION_COOKIES.contains(c.getName()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        UUID customerId;
        try {
            customerId = customers.activeCustomerId().orElse(null);
        } catch (DataAccessException ex) {
            // This includes running the skeleton before Account migrations have landed.
            logger.warn("Cannot check dev customer. Check the core database and Account migrations.");
            unavailable(response);
            return;
        }
        if (customerId == null) {
            unavailable(response);
            return;
        }
        request.setAttribute(DevCustomerFilter.class.getName(), customerId);
        Principal customer = customerId::toString;
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public Principal getUserPrincipal() {
                return customer;
            }

            @Override
            public String getRemoteUser() {
                return customer.getName();
            }

            @Override
            public boolean isUserInRole(String role) {
                return "CUSTOMER".equals(role);
            }
        }, response);
    }

    private void unavailable(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(mapper.writeValueAsString(ErrorResponse.of("DEV_CUSTOMER_UNAVAILABLE",
                "Check the Account schema and load an active A1 customer from the development seed.")));
    }
}
