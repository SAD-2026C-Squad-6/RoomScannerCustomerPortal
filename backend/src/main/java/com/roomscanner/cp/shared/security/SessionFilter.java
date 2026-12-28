package com.roomscanner.cp.shared.security;

import com.roomscanner.cp.account.api.SessionLookup;
import com.roomscanner.cp.shared.error.ApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

final class SessionFilter extends OncePerRequestFilter {
    private final AccessTokens tokens;
    private final AuthRedis redis;
    private final SessionLookup sessions;
    private final AccountKeys keys;
    private final ObjectMapper mapper;

    SessionFilter(AccessTokens tokens, AuthRedis redis, SessionLookup sessions, AccountKeys keys, ObjectMapper mapper) {
        this.tokens = tokens;
        this.redis = redis;
        this.sessions = sessions;
        this.keys = keys;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean write = !Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod());
        boolean service = BrowserSecurity.stripeWebhook(request);
        String origin = request.getHeader("Origin");
        if (!service && (write || (origin != null && path.equals("/auth/csrf"))) && !keys.origin().equals(origin)) {
            BrowserSecurity.error(mapper, response, 403, "CSRF_INVALID");
            return;
        }
        if (path.equals("/auth/activate")) response.setHeader("Referrer-Policy", "no-referrer");
        try {
            if (!service && !BrowserSecurity.ACTIVATION_RESEND.matches(request) && !isPublic(path)) {
                authenticate(request, path);
            }
        } catch (ApiException ex) {
            BrowserSecurity.error(mapper, response, ex.status().value(), ex.code());
            return;
        } catch (DataAccessException ex) {
            BrowserSecurity.error(mapper, response, 503, "AUTH_DEPENDENCY_UNAVAILABLE");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isPublic(String path) {
        return Set.of("/auth/register", "/auth/login", "/auth/refresh", "/auth/activate", "/auth/csrf",
                "/auth/sso/google", "/auth/sso/google/callback", "/auth/sso/session", "/auth/sso/register",
                "/countries", "/cities", "/search", "/actuator/health").contains(path)
                || path.matches("/providers/[^/]+/rooms");
    }

    private void authenticate(HttpServletRequest request, String path) {
        String header = request.getHeader("Authorization");
        if (header == null) {
            // Only the explicit loopback dev fixture wraps a request with a CUSTOMER principal.
            if (request.getAttribute(DevCustomerFilter.class.getName()) instanceof UUID fake
                    && !path.equals("/auth/logout")) {
                install(new CurrentPrincipal(fake, "CUSTOMER", null));
            }
            return;
        }
        if (!header.startsWith("Bearer ")) throw AccessTokens.invalid();
        var verified = tokens.authenticate(header.substring(7));
        var user = verified.user();
        boolean logout = "POST".equals(request.getMethod()) && "/auth/logout".equals(path);
        if (logout && tokens.expired(verified)
                && !sessions.canRefresh(user.accountId(), user.familyId(), keys.readCookie(request))) {
            throw AccessTokens.invalid();
        }
        tokens.requireLive(verified);
        if (logout) {
            // Logout also accepts a retry after SQL committed and Redis failed.
            request.setAttribute("verifiedAccess", verified);
        } else if (redis.revoked(verified.tokenId())
                || !sessions.active(user.accountId(), user.familyId(), user.role(), verified.version())) {
            throw AccessTokens.invalid();
        }
        install(user);
    }

    private void install(CurrentPrincipal user) {
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.role())));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
