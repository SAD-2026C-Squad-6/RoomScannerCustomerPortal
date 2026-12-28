package com.roomscanner.cp.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.roomscanner.cp.shared.error.ApiException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AccountKeysTest {
    @TempDir Path dir;

    @Test
    void deploymentRequiresExplicitKeys() {
        assertThatThrownBy(() -> new AccountKeys("https://portal.test", "", "", "", true, dir))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("CP_ACCESS_KEY");
        assertThat(dir).isEmptyDirectory();
    }

    @Test
    void httpsNeedsAThirdKeyOnlyWhenResendIsEnabled() throws Exception {
        String access = java.util.Base64.getEncoder().encodeToString(new byte[32]);
        byte[] other = new byte[32];
        other[0] = 1;
        String passport = java.util.Base64.getEncoder().encodeToString(other);
        var disabled = new AccountKeys("https://portal.test", access, passport, "", false, dir);
        assertThatThrownBy(disabled::activation).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new AccountKeys("https://portal.test", access, passport, "", true, dir))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("CP_ACTIVATION_KEY");
        assertThat(dir).isEmptyDirectory();
    }

    @Test
    void activationKeyCannotReuseEitherExistingKey() {
        String access = java.util.Base64.getEncoder().encodeToString(new byte[32]);
        byte[] other = new byte[32];
        other[0] = 1;
        String passport = java.util.Base64.getEncoder().encodeToString(other);
        for (String repeated : java.util.List.of(access, passport)) {
            assertThatThrownBy(() -> new AccountKeys("https://portal.test", access, passport, repeated, true, dir))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Separate keys");
        }
    }

    @Test
    void developmentKeysArePrivateSeparateAndStable() throws Exception {
        var first = new AccountKeys("http://localhost:5173", "", "", "", true, dir);
        var next = new AccountKeys("http://localhost:5173", "", "", "", true, dir);
        assertThat(first.access()).isEqualTo(next.access()).isNotEqualTo(next.passport());
        assertThat(first.passport()).isEqualTo(next.passport());
        assertThat(first.activation()).isEqualTo(next.activation());
        assertThat(first.activation().getAlgorithm()).isEqualTo("HmacSHA256");
        for (String name : new String[]{"access.key", "passport.key", "activation.key"}) {
            Path path = dir.resolve(name);
            if (Files.getFileAttributeView(path, PosixFileAttributeView.class) != null) {
                assertThat(Files.getPosixFilePermissions(path)).isEqualTo(PosixFilePermissions.fromString("rw-------"));
            } else {
                var acl = Files.getFileAttributeView(path, AclFileAttributeView.class);
                assertThat(acl.getAcl()).extracting(AclEntry::principal).containsOnly(acl.getOwner());
            }
        }
    }

    @Test
    void concurrentFirstStartsShareTheSameCompleteKeys() throws Exception {
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var start = new java.util.concurrent.CountDownLatch(1);
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<AccountKeys>>();
            for (int i = 0; i < 8; i++) {
                tasks.add(executor.submit(() -> {
                    start.await();
                    return new AccountKeys("http://localhost:5173", "", "", "", true, dir);
                }));
            }
            start.countDown();
            var winner = tasks.getFirst().get();
            for (var task : tasks) {
                assertThat(task.get().access()).isEqualTo(winner.access());
                assertThat(task.get().passport()).isEqualTo(winner.passport());
            }
        }
        try (var files = Files.list(dir)) {
            assertThat(files).hasSize(3);
        }
    }

    @Test
    void malformedExistingKeyIsNeverReplaced() throws Exception {
        var file = Files.writeString(dir.resolve("access.key"), "bad");
        assertThatThrownBy(() -> new AccountKeys("http://localhost:5173", "", "", "", true, dir))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Files.readString(file)).isEqualTo("bad");
    }

    @Test
    void differentAudienceOrIssuerCannotAuthenticate() throws Exception {
        var keys = new AccountKeys("http://localhost:5173", "", "", "", true, dir);
        Clock clock = Clock.systemUTC();
        var tokens = new AccessTokens(keys, clock);
        var principal = new CurrentPrincipal(UUID.randomUUID(), "CUSTOMER", UUID.randomUUID());
        var issued = tokens.issue(principal, 1, clock.instant().plusSeconds(600));
        assertThat(tokens.verify(issued.value()).user()).isEqualTo(principal);
        var token = EncryptedJWT.parse(issued.value());
        token.decrypt(new DirectDecrypter(keys.access()));
        var claims = token.getJWTClaimsSet();
        for (var other : new JWTClaimsSet[]{
                new JWTClaimsSet.Builder(claims).issuer("another-portal").build(),
                new JWTClaimsSet.Builder(claims).audience("https://other.test").build()}) {
            var different = new EncryptedJWT(token.getHeader(), other);
            different.encrypt(new DirectEncrypter(keys.access()));
            assertThatThrownBy(() -> tokens.verify(different.serialize()))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("ACCESS_TOKEN_INVALID"));
        }
    }
}
