package com.roomscanner.cp.account.controller;

import com.roomscanner.cp.account.dto.AccountRequests.Credentials;
import com.roomscanner.cp.account.dto.GoogleData.*;
import com.roomscanner.cp.account.service.GoogleInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.AccountKeys;
import com.roomscanner.cp.shared.security.LoginSource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("google")
@RequestMapping("/auth/sso")
class GoogleController {
    private final GoogleInternalApi sso;
    private final AccountKeys keys;
    private final LoginSource source;
    private final SessionCookies cookies;
    private final CsrfTokenRepository csrf;
    private final String name;

    GoogleController(GoogleInternalApi sso, AccountKeys keys, LoginSource source, SessionCookies cookies,
                     CsrfTokenRepository csrf) {
        this.sso = sso;
        this.keys = keys;
        this.source = source;
        this.cookies = cookies;
        this.csrf = csrf;
        this.name = keys.local() ? "rs-sso-dev" : "__Host-rs-sso";
    }

    @GetMapping("/google")
    ResponseEntity<Void> begin(HttpServletRequest request) {
        try {
            sso.requireSignedOut(keys.readCookie(request));
            Start start = sso.begin(source.of(request));
            return redirect(start.destination(), start.binding());
        } catch (ApiException failure) {
            return error(failure);
        }
    }

    @GetMapping("/google/callback")
    ResponseEntity<Void> callback(HttpServletRequest request) {
        String binding = binding(request);
        String state = single(request,"state");
        String code = request.getParameter("error") == null ? single(request,"code") : null;
        try {
            return redirect(sso.complete(state,binding,code).destination(), binding);
        } catch (ApiException failure) {
            return error(failure);
        }
    }

    private String single(HttpServletRequest request, String key) {
        String[] values = request.getParameterValues(key);
        return values != null && values.length == 1 ? values[0] : null;
    }

    private String binding(HttpServletRequest request) {
        String found = null;
        if (request.getCookies() != null) {
            for (var c : request.getCookies()) {
                if (!name.equals(c.getName())) continue;
                if (found != null) return null;
                found = c.getValue();
            }
        }
        return found;
    }

    private ResponseEntity<Void> error(ApiException failure) {
        String error = switch (failure.code()) {
            case "SSO_ACCOUNT_CONFLICT" -> "SSO_ACCOUNT_CONFLICT";
            case "SSO_FAILED" -> "SSO_FAILED";
            default -> "SSO_UNAVAILABLE";
        };
        return redirect(URI.create(keys.origin() + "/auth/sso/result?error=" + error),null);
    }

    private ResponseCookie bindingCookie(String binding, int seconds) {
        return ResponseCookie.from(name,binding).httpOnly(true).secure(!keys.local())
                .path("/").sameSite("Lax").maxAge(seconds).build();
    }

    private ResponseEntity<Void> redirect(URI destination, String binding) {
        var response = ResponseEntity.status(HttpStatus.FOUND).location(destination)
                .cacheControl(CacheControl.noStore()).header("Referrer-Policy","no-referrer");
        if (binding != null) response.header(HttpHeaders.SET_COOKIE, bindingCookie(binding,600).toString());
        return response.build();
    }

    @PostMapping("/session")
    Credentials login(@RequestBody Exchange form, HttpServletRequest request, HttpServletResponse response) {
        sso.requireSignedOut(keys.readCookie(request));
        var session = sso.login(form.ticket(), binding(request), source.of(request));
        clear(request, response);
        return cookies.send(session, response);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    SignupResult register(@RequestBody Signup form, HttpServletRequest request, HttpServletResponse response) {
        sso.requireSignedOut(keys.readCookie(request));
        var result = sso.register(form,binding(request),source.of(request));
        clear(request, response);
        var token = cookies.send(result.session(), response);
        return new SignupResult(result.customerId(), "ACTIVE", "SSO", token.accessToken(),
                token.tokenType(),token.expiresIn(),token.role());
    }

    private void clear(HttpServletRequest request, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, bindingCookie("",0).toString());
        csrf.saveToken(null, request, response);
    }
}
