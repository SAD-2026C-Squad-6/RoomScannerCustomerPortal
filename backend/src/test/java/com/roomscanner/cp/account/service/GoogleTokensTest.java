package com.roomscanner.cp.account.service;

import static org.assertj.core.api.Assertions.*;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jwt.*;
import com.roomscanner.cp.account.dto.GoogleData.State;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import tools.jackson.databind.json.JsonMapper;

class GoogleTokensTest {
    private static RSAKey key;
    private static GoogleTokens verifier;
    private static final Clock CLOCK = Clock.systemUTC();

    @BeforeAll
    static void init() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test").generate();
        verifier = new GoogleTokens("client", CLOCK, new ImmutableJWKSet<>(new JWKSet(key.toPublicJWK())));
    }

    JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder().issuer("https://accounts.google.com").subject("1234")
                .audience("client").issueTime(Date.from(CLOCK.instant()))
                .expirationTime(Date.from(CLOCK.instant().plusSeconds(3600))).claim("nonce","nonce")
                .claim("email","minh+test@example.org").claim("email_verified",true);
    }

    String signed(JWTClaimsSet.Builder claims, RSAKey signer) throws Exception {
        var token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(),claims.build());
        token.sign(new RSASSASigner(signer));
        return token.serialize();
    }

    @Test
    void verifiesProviderIdentityAndRejectsInvalidClaimsAndUntrustedKeys() throws Exception {
        var verified = verifier.verify(signed(claims(),key),"nonce");
        assertThat(verified.subject()).isEqualTo("1234");
        assertThat(verified.verified()).isTrue();
        for (var altered : List.of(claims().issuer("other"), claims().audience("other"), claims().subject(""),
                claims().claim("azp","other"), claims().claim("nonce","different"),
                claims().expirationTime(Date.from(CLOCK.instant().minusSeconds(60))),
                claims().issueTime(Date.from(CLOCK.instant().plusSeconds(180))),
                claims().audience(List.of("client","other")))) {
            rejected(signed(altered,key));
        }
        rejected(signed(claims(),new RSAKeyGenerator(2048).keyID("test").generate()));
        rejected(new PlainJWT(claims().build()).serialize());
        rejected("malformed");
    }

    @Test
    void unavailableKeySetAndExpiredTokensFailClosed() throws Exception {
        String signed = signed(claims(),key);
        var down = new GoogleTokens("client", CLOCK, (selector, context) -> {
            throw new KeySourceException("Test outage");
        });
        assertThatThrownBy(() -> down.verify(signed,"nonce")).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.code()).isEqualTo("SSO_UNAVAILABLE"));
        var future = new GoogleTokens("client", Clock.offset(CLOCK,Duration.ofHours(2)),
                new ImmutableJWKSet<>(new JWKSet(key.toPublicJWK())));
        assertThatThrownBy(() -> future.verify(signed,"nonce")).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.code()).isEqualTo("SSO_FAILED"));
    }

    void rejected(String token) {
        assertThatThrownBy(() -> verifier.verify(token, "nonce")).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.code()).isEqualTo("SSO_FAILED"));
    }

    @Test
    void pkceChallengeMatchesThePublishedExampleAndFormValuesAreEncoded() {
        var provider = new GoogleProvider("client","a+b&c",verifier,JsonMapper.builder().build());
        try {
            var state = new State("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk",
                    "nonce","https://portal.test/api/auth/sso/google/callback",CLOCK.instant());
            assertThat(provider.authorize("state",state).getRawQuery())
                    .contains("code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM")
                    .doesNotContain(state.verifier());
            assertThat(provider.form("a+b/?&=",state)).contains("code=a%2Bb%2F%3F%26%3D",
                    "code_verifier=" + state.verifier(), "client_secret=a%2Bb%26c");
        } finally {
            provider.close();
        }
    }
}
