package com.roomscanner.cp.shared.security;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Independent JWE and passport keys. Only a local browser origin permits development key generation. */
@Component
public final class AccountKeys {
    private final SecretKey access;
    private final SecretKey passport;
    private final String origin;
    private final boolean local;

    public AccountKeys(@Value("${cp.auth.origin}") String origin,
                       @Value("${cp.auth.access-key}") String accessKey,
                       @Value("${cp.auth.passport-key}") String passportKey,
                       @Value("${cp.auth.local-key-dir}") Path directory) throws IOException {
        var uri = URI.create(origin);
        if (uri.getHost() == null || !origin.equals(uri.getScheme() + "://" + uri.getRawAuthority())
                || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("Expected a browser origin without a path");
        }
        local = "http".equals(uri.getScheme()) && ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()));
        if (!local && !"https".equals(uri.getScheme())) {
            throw new IllegalArgumentException("HTTPS required outside loopback development");
        }
        this.origin = origin;
        access = key(accessKey, directory.resolve("access.key"));
        passport = key(passportKey, directory.resolve("passport.key"));
        if (access.equals(passport)) {
            throw new IllegalArgumentException("Separate keys required");
        }
    }

    private SecretKey key(String configured, Path path) throws IOException {
        byte[] bytes;
        if (!configured.isBlank()) {
            bytes = Base64.getDecoder().decode(configured);
        } else if (local) {
            Files.createDirectories(path.getParent());
            if (Files.notExists(path)) {
                bytes = new byte[32];
                new SecureRandom().nextBytes(bytes);
                Files.write(path, bytes, StandardOpenOption.CREATE_NEW);
            }
            bytes = Files.readAllBytes(path);
        } else {
            throw new IllegalArgumentException("Supply CP_ACCESS_KEY and CP_PASSPORT_KEY for HTTPS");
        }
        if (bytes.length != 32) throw new IllegalArgumentException("Expected a 32-byte key");
        return new SecretKeySpec(bytes, "AES");
    }

    public String cookieName() { return local ? "rs-refresh-dev" : "__Host-rs-refresh"; }

    public String readCookie(jakarta.servlet.http.HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        return java.util.Arrays.stream(request.getCookies()).filter(c -> cookieName().equals(c.getName()))
                .map(jakarta.servlet.http.Cookie::getValue).findFirst().orElse(null);
    }

    SecretKey access() { return access; }
    public SecretKey passport() { return passport; }
    public String origin() { return origin; }
    public boolean local() { return local; }
}
