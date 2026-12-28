package com.roomscanner.cp.shared.security;

import com.roomscanner.cp.account.api.SessionLookup;
import com.roomscanner.cp.shared.error.ErrorResponse;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
class BrowserSecurity {
    // Both filters must agree on the exact anonymous POST. Origin and CSRF checks still apply.
    static final PathPatternRequestMatcher ACTIVATION_RESEND = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/auth/activation/resend");

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        // 16-byte salt, 32-byte output, one lane, 19 MiB, two passes. Stored as $argon2id$...
        return new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
    }

    @Bean
    CookieCsrfTokenRepository csrfRepository(AccountKeys keys) {
        var repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(c -> c.path("/").secure(!keys.local()).sameSite("Lax"));
        return repository;
    }

    @Bean
    SecurityFilterChain portal(HttpSecurity http, CsrfTokenRepository csrf, AccountKeys keys,
                               AccessTokens tokens, AuthRedis redis, SessionLookup sessions, ObjectMapper mapper,
                               ObjectProvider<DevCustomerFilter> fixture) throws Exception {
        var rawHeader = new CsrfTokenRequestAttributeHandler() {
            @Override
            public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken token) {
                return request.getHeader(token.getHeaderName());
            }
        };
        var guard = new SessionFilter(tokens, redis, sessions, keys, mapper);
        var dev = fixture.getIfAvailable();
        if (dev != null) http.addFilterBefore(dev, CsrfFilter.class);
        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable()).formLogin(c -> c.disable()).httpBasic(c -> c.disable())
                .logout(c -> c.disable())
                // Bearer validation repeats on every request. Only login and logout rotate CSRF.
                .csrf(c -> c.csrfTokenRepository(csrf).csrfTokenRequestHandler(rawHeader)
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
                        .ignoringRequestMatchers(BrowserSecurity::stripeWebhook))
                .addFilterBefore(guard, CsrfFilter.class)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((r, s, ex) -> error(mapper, s, 401, "ACCESS_TOKEN_INVALID"))
                        .accessDeniedHandler((r, s, ex) -> error(mapper, s, 403,
                                ex instanceof org.springframework.security.web.csrf.CsrfException
                                        ? "CSRF_INVALID" : "FORBIDDEN")))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(ACTIVATION_RESEND).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/db", "/auth/csrf", "/auth/activate",
                                "/auth/sso/google", "/auth/sso/google/callback",
                                "/countries", "/cities", "/search", "/providers/*/rooms").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/register", "/auth/login", "/auth/refresh",
                                "/auth/sso/register", "/auth/sso/session").permitAll()
                        // Stripe is not signed in: StripeWebhookService checks its signature (#79).
                        .requestMatchers(HttpMethod.POST, "/webhooks/stripe").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/logout").authenticated()
                        // The Upgrade itself grants no data access. NotificationSocket authenticates the first frame.
                        .requestMatchers(HttpMethod.GET, "/ws/notifications").permitAll()
                        .requestMatchers("/admin/events", "/admin/events/*").hasRole("ADMIN")
                        .requestMatchers("/customers/me", "/customers/me/avatar", "/providers/*/rating-stats",
                                "/subscriptions", "/subscriptions/me", "/events", "/events/favorites",
                                "/events/*/favorite", "/reviews", "/reviews/*", "/bookings/me", "/orders",
                                "/orders/*", "/orders/*/cancel", "/payments", "/notifications",
                                "/notifications/*/read").hasRole("CUSTOMER")
                        // WebSocket needs its own trust check.
                        .anyRequest().denyAll()).build();
    }

    // Booking outcomes arrive via Kafka. Only Stripe's exact POST uses a signature instead of browser CSRF.
    static boolean stripeWebhook(HttpServletRequest request) {
        return "POST".equals(request.getMethod())
                && request.getRequestURI().equals(request.getContextPath() + "/webhooks/stripe");
    }

    static void error(ObjectMapper mapper, HttpServletResponse response, int status, String code) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setHeader("Cache-Control", "no-store");
        mapper.writeValue(response.getOutputStream(), ErrorResponse.of(code, "Request could not be authorized."));
    }
}
