package com.roomscanner.cp.account.controller;

import com.roomscanner.cp.account.dto.AccountRequests.Credentials;
import com.roomscanner.cp.account.dto.AccountRequests.Session;
import com.roomscanner.cp.shared.security.AccountKeys;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
class SessionCookies {
    private final AccountKeys settings;
    private final Clock clock;

    SessionCookies(AccountKeys settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    Credentials send(Session session, HttpServletResponse response) {
        var remaining = Duration.between(clock.instant(), session.expiresAt());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(session.cookie(), remaining.isNegative() ? Duration.ZERO : remaining).toString());
        return session.body();
    }

    ResponseCookie cookie(String value, Duration age) {
        return ResponseCookie.from(settings.cookieName(), value).httpOnly(true).secure(!settings.local())
                .sameSite("Lax").path("/").maxAge(age).build();
    }
}
