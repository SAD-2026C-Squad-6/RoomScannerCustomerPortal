package com.roomscanner.cp.account.controller;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.AccountKeys;
import java.net.URI;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

/** Keep the normal account pages usable even when the optional Google sandbox is off. */
@RestController
@Profile("!google")
@RequestMapping("/auth/sso")
class GoogleUnavailableController {
    private final AccountKeys keys;

    GoogleUnavailableController(AccountKeys keys) { this.keys = keys; }

    @GetMapping({"/google", "/google/callback"})
    ResponseEntity<Void> unavailable() {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(keys.origin() + "/auth/sso/result?error=SSO_UNAVAILABLE"))
                .cacheControl(CacheControl.noStore()).header("Referrer-Policy", "no-referrer").build();
    }

    @PostMapping({"/session", "/register"})
    void exchange() {
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SSO_UNAVAILABLE", "Google sign-in is unavailable.");
    }
}
