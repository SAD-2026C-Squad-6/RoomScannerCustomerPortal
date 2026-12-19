package com.roomscanner.cp.review.controller;

import com.roomscanner.cp.shared.error.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Profile("reviews")
class ReviewAccess {
    private static final String HEADER = "X-Service-Auth";

    /** Partner credentials are valid on this read path alone. All browser calls use BrowserSecurity. */
    @Bean
    @Order(1)
    SecurityFilterChain partnerRating(HttpSecurity http, ObjectMapper json,
            @Value("${CP_REVIEW_SERVICE_AUTH:}") String key) throws Exception {
        return http.securityMatcher(r -> "GET".equals(r.getMethod()) && r.getHeader(HEADER) != null
                        && r.getRequestURI().matches("/providers/[^/]+/rating-stats"))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .exceptionHandling(e -> e.authenticationEntryPoint((request, response, failure) -> {
                    response.setStatus(401);
                    response.setContentType("application/json");
                    response.setHeader("Cache-Control", "no-store");
                    json.writeValue(response.getOutputStream(), ErrorResponse.of("UNAUTHORIZED",
                            "Request could not be authorized."));
                }))
                .authorizeHttpRequests(a -> a.anyRequest().access((authentication, request) ->
                        new AuthorizationDecision(authorized(request.getRequest(), key))))
                .build();
    }

    private boolean authorized(HttpServletRequest request, String key) {
        var headers = Collections.list(request.getHeaders(HEADER));
        return !key.isBlank() && headers.size() == 1 && request.getHeader("Authorization") == null
                && request.getHeader("Cookie") == null && request.getHeader("Origin") == null
                && MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8),
                        headers.getFirst().getBytes(StandardCharsets.UTF_8));
    }
}
