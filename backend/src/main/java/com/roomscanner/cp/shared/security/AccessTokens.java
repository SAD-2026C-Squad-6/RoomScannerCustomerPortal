package com.roomscanner.cp.shared.security;

import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.roomscanner.cp.shared.error.ApiException;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class AccessTokens {
    private static final String ISSUER = "roomscanner-cp";
    private static final JOSEObjectType TYPE = new JOSEObjectType("at+jwt");
    private static final JWEHeader HEADER = new JWEHeader.Builder(JWEAlgorithm.DIR, EncryptionMethod.A256GCM)
            .type(TYPE).keyID("cp-1").build();
    private final AccountKeys keys;
    private final Clock clock;

    public AccessTokens(AccountKeys keys, Clock clock) {
        this.keys = keys;
        this.clock = clock;
    }

    public record Issued(String value, long lifetime) {}
    public record Verified(CurrentPrincipal user, UUID tokenId, long version, Instant expiry) {}

    public Issued issue(CurrentPrincipal principal, long version, Instant familyExpiry) {
        return issue(principal, version, familyExpiry, null);
    }

    public Issued issue(CurrentPrincipal principal, long version, Instant familyExpiry, String googleSubject) {
        Instant start = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        long lifetime = Math.min(900, ChronoUnit.SECONDS.between(start, familyExpiry));
        if (lifetime <= 0) throw invalid();
        var claims = new JWTClaimsSet.Builder().issuer(ISSUER).audience(keys.origin())
                .subject(principal.getName()).jwtID(UUID.randomUUID().toString()).issueTime(Date.from(start))
                .expirationTime(Date.from(start.plusSeconds(lifetime))).claim("role", principal.role())
                .claim("sid", principal.familyId().toString()).claim("auth_version", version)
                .claim("purpose", "ACCESS");
        if (googleSubject != null) claims.claim("provider", "GOOGLE").claim("provider_subject", googleSubject);
        try {
            var token = new EncryptedJWT(HEADER, claims.build());
            token.encrypt(new DirectEncrypter(keys.access()));
            return new Issued(token.serialize(), lifetime);
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot issue access token", e);
        }
    }

    public Verified verify(String value) {
        Verified verified = authenticate(value);
        requireLive(verified);
        return verified;
    }

    boolean expired(Verified access) {
        return !access.expiry().isAfter(clock.instant());
    }

    void requireLive(Verified access) {
        if (expired(access)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ACCESS_TOKEN_EXPIRED", "Please refresh your session.");
        }
    }

    Verified authenticate(String value) {
        if (value == null || value.length() > 4096) throw invalid();
        try {
            var token = EncryptedJWT.parse(value);
            if (!HEADER.toJSONObject().equals(token.getHeader().toJSONObject())) throw invalid();
            token.decrypt(new DirectDecrypter(keys.access()));
            var c = token.getJWTClaimsSet();
            if (!ISSUER.equals(c.getIssuer()) || !List.of(keys.origin()).equals(c.getAudience())
                    || !"ACCESS".equals(c.getStringClaim("purpose"))
                    || !Set.of("CUSTOMER", "ADMIN").contains(c.getStringClaim("role"))) throw invalid();

            var user = new CurrentPrincipal(UUID.fromString(c.getSubject()), c.getStringClaim("role"),
                    UUID.fromString(c.getStringClaim("sid")));
            UUID id = UUID.fromString(c.getJWTID());
            long version = c.getLongClaim("auth_version");
            Instant issued = c.getIssueTime().toInstant();
            Instant expiry = c.getExpirationTime().toInstant();
            Instant now = clock.instant();
            if (issued.isAfter(now.plusSeconds(30)) || !expiry.isAfter(issued)
                    || expiry.isAfter(issued.plusSeconds(900)) || version < 1) throw invalid();
            return new Verified(user, id, version, expiry);
        } catch (ParseException | JOSEException | IllegalArgumentException | NullPointerException e) {
            throw invalid();
        }
    }

    public static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "ACCESS_TOKEN_INVALID", "Please sign in.");
    }
}
