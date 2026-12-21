package com.roomscanner.cp.search.controller;

import com.roomscanner.cp.shared.error.ErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * The speed limit on the search endpoints guests may call (contract §4, "with throttling"): each visitor address
 * gets {@code cp.search.guest-limit-per-minute} calls per clock minute to {@code /cities}, {@code /search} and
 * {@code /providers/{id}/rooms}. The next call gets 429 {@code SEARCH_RATE_LIMITED} with {@code Retry-After}.
 *
 * <p>The counts live in this program's memory and start again every minute, which is enough for one backend.
 * Behind nginx (Docker) every visitor has nginx's address for now; see {@link #visitorAddress}.
 */
@Component
public class GuestThrottleFilter extends OncePerRequestFilter {

    private static final Set<String> GUEST_PATHS = Set.of("/cities", "/search");
    private static final String ROOMS_PATH = "/providers/[^/]+/rooms";

    private final int limitPerMinute;
    private final Clock clock;
    private final ObjectMapper mapper;
    private final Map<String, Integer> callsThisMinute = new HashMap<>();
    private long currentMinute = -1;

    @Autowired
    public GuestThrottleFilter(@Value("${cp.search.guest-limit-per-minute:60}") int limitPerMinute,
            ObjectMapper mapper) {
        this(limitPerMinute, mapper, Clock.systemUTC());
    }

    /** For tests: a clock they can move to the next minute. */
    GuestThrottleFilter(int limitPerMinute, ObjectMapper mapper, Clock clock) {
        this.limitPerMinute = limitPerMinute;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // The path as the server decoded and tidied it, the same one Spring uses to find the controller.
        // The raw request URI would let "/%73earch" (an encoded "s") reach /search without being counted.
        // Tomcat puts the whole path in the servlet path; test requests (MockMvc) put it in the path info.
        String path = request.getServletPath() + Objects.requireNonNullElse(request.getPathInfo(), "");
        return !GUEST_PATHS.contains(path) && !path.matches(ROOMS_PATH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (countCall(visitorAddress(request))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(429);
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(secondsUntilNextMinute()));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(mapper.writeValueAsString(ErrorResponse.of("SEARCH_RATE_LIMITED",
                "Too many searches. Please wait a moment and try again.")));
    }

    /** Counts one call for this address; false when it is over the limit. A new minute starts every count at 0. */
    private synchronized boolean countCall(String address) {
        long minute = clock.millis() / 60_000;
        if (minute != currentMinute) {
            callsThisMinute.clear(); // also drops the addresses of the last minute, so the map never grows
            currentMinute = minute;
        }
        return callsThisMinute.merge(address, 1, Integer::sum) <= limitPerMinute;
    }

    private long secondsUntilNextMinute() {
        long millisLeft = 60_000 - clock.millis() % 60_000;
        return (millisLeft + 999) / 1000; // rounded up, so the client never retries too early
    }

    /**
     * Who is calling. For now the network address the call came from. TODO once Minh's {@code LoginSource}
     * (PR #96) is on dev: use it, so the real visitor behind nginx is counted, not nginx.
     */
    private static String visitorAddress(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
