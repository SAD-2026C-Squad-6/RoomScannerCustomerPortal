package com.roomscanner.cp.account.controller;

import com.roomscanner.cp.account.dto.AccountRequests.*;
import com.roomscanner.cp.account.service.AuthInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.AccessTokens;
import com.roomscanner.cp.shared.security.AccountKeys;
import com.roomscanner.cp.shared.security.LoginSource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
class AuthController {
    private final AuthInternalApi auth;
    private final AccountKeys settings;
    private final CsrfTokenRepository csrf;
    private final Clock clock;
    private final LoginSource source;

    AuthController(AuthInternalApi auth, AccountKeys settings, CsrfTokenRepository csrf, Clock clock, LoginSource source) {
        this.source = source;
        this.auth = auth;
        this.settings = settings;
        this.csrf = csrf;
        this.clock = clock;
    }

    @GetMapping("/csrf")
    Csrf bootstrap(CsrfToken token) {
        token.getToken();
        return new Csrf(token.getHeaderName(), "XSRF-TOKEN");
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Registration register(@RequestBody Register request, HttpServletRequest http) {
        return auth.register(request, source.of(http));
    }

    @GetMapping("/activate")
    Registration activate(@RequestParam(required = false) String token, HttpServletRequest request) {
        return auth.activate(token, source.of(request));
    }

    @PostMapping("/login")
    Credentials login(@RequestBody Login login, HttpServletRequest request, HttpServletResponse response) {
        Session session = auth.login(login, source.of(request));
        csrf.saveToken(null, request, response);
        return send(session, response);
    }

    @PostMapping("/refresh")
    Credentials refresh(@RequestBody(required = false) byte[] body, HttpServletRequest request, HttpServletResponse response) {
        if (body != null && body.length > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Refresh uses the cookie only.");
        }
        return send(auth.refresh(settings.readCookie(request), source.of(request)), response);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@RequestAttribute("verifiedAccess") AccessTokens.Verified access,
                HttpServletRequest request, HttpServletResponse response) {
        if (auth.logout(access, settings.readCookie(request))) {
            response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
        }
        csrf.saveToken(null, request, response);
    }

    private Credentials send(Session session, HttpServletResponse response) {
        var remaining = Duration.between(clock.instant(), session.expiresAt());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(session.cookie(), remaining.isNegative() ? Duration.ZERO : remaining).toString());
        return session.body();
    }

    private ResponseCookie cookie(String value, Duration age) {
        return ResponseCookie.from(settings.cookieName(), value).httpOnly(true).secure(!settings.local())
                .sameSite("Lax").path("/").maxAge(age).build();
    }
}
