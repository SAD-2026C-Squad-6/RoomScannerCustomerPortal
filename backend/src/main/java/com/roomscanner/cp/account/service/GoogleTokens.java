package com.roomscanner.cp.account.service;

import com.nimbusds.jose.*;
import com.nimbusds.jose.jwk.source.*;
import com.nimbusds.jose.proc.*;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jwt.*;
import com.nimbusds.jwt.proc.*;
import com.roomscanner.cp.account.dto.GoogleData.Identity;
import java.net.*;
import java.text.ParseException;
import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Use Google's published key set only. The incoming token cannot choose a server or algorithm. */
@Component
@Profile("google")
class GoogleTokens {
    private final String client;
    private final Clock clock;
    private final DefaultJWTProcessor<SecurityContext> validator = new DefaultJWTProcessor<>();

    @Autowired
    GoogleTokens(@Value("${CP_GOOGLE_CLIENT_ID}") String client, Clock clock) throws MalformedURLException {
        this(client, clock, JWKSourceBuilder.<SecurityContext>create(
                URI.create("https://www.googleapis.com/oauth2/v3/certs").toURL(),
                new DefaultResourceRetriever(2500, 4000, 65536)).retrying(false).build());
    }

    GoogleTokens(String client, Clock clock, JWKSource<SecurityContext> keys) {
        this.client = client;
        this.clock = clock;
        validator.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, keys));
        var checks = new DefaultJWTClaimsVerifier<SecurityContext>(client, new JWTClaimsSet.Builder().build(),
                Set.of("iss","aud","exp","iat","sub","nonce")) {
            @Override
            protected Date currentTime() { return Date.from(clock.instant()); }
        };
        // Allow small positive skew on nbf. The explicit expiry check below remains strict.
        checks.setMaxClockSkew(60);
        validator.setJWTClaimsSetVerifier(checks);
    }

    Identity verify(String raw, String nonce) {
        if (raw == null || raw.isBlank() || raw.length() > 16384) throw GoogleProvider.failed();
        try {
            JWTClaimsSet c = validator.process(raw, null);
            var now = clock.instant();
            String party = c.getStringClaim("azp");
            if (!Set.of("accounts.google.com","https://accounts.google.com").contains(c.getIssuer())
                    || !List.of(client).equals(c.getAudience()) || (party != null && !client.equals(party))
                    || !nonce.equals(c.getStringClaim("nonce")) || c.getSubject().isBlank()
                    || c.getSubject().length() > 255 || c.getSubject().indexOf(0) >= 0
                    || c.getIssueTime().toInstant().isAfter(now.plusSeconds(60))
                    || c.getIssueTime().toInstant().isBefore(now.minusSeconds(660))
                    || !c.getExpirationTime().toInstant().isAfter(now)
                    || !c.getIssueTime().before(c.getExpirationTime())) throw GoogleProvider.failed();
            return new Identity(c.getSubject(), c.getStringClaim("email"),
                    Boolean.TRUE.equals(c.getClaim("email_verified")));
        } catch (KeySourceException ex) {
            throw GoogleProvider.unavailable();
        } catch (ParseException | BadJOSEException | JOSEException | IllegalArgumentException | NullPointerException ex) {
            throw GoogleProvider.failed();
        }
    }
}
