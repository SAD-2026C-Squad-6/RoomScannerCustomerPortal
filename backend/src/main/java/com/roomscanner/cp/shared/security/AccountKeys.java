package com.roomscanner.cp.shared.security;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Independent access, passport and activation keys. Only a local browser origin permits development key generation. */
@Component
public final class AccountKeys {
    private final SecretKey access;
    private final SecretKey passport;
    private final SecretKey activation;
    private final String origin;
    private final boolean local;

    public AccountKeys(@Value("${cp.auth.origin}") String origin,
                       @Value("${cp.auth.access-key}") String accessKey,
                       @Value("${cp.auth.passport-key}") String passportKey,
                       @Value("${cp.auth.activation-key}") String activationKey,
                       @Value("${cp.notifications.activation-enabled:false}") boolean resendEnabled,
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
        if (!resendEnabled && activationKey.isBlank()) {
            activation = null;
        } else {
            SecretKey material = key(activationKey, directory.resolve("activation.key"));
            if (access.equals(material) || passport.equals(material)) {
                throw new IllegalArgumentException("Separate keys required");
            }
            activation = new SecretKeySpec(material.getEncoded(), "HmacSHA256");
        }
    }

    private SecretKey key(String configured, Path path) throws IOException {
        byte[] bytes;
        if (!configured.isBlank()) {
            bytes = Base64.getDecoder().decode(configured);
        } else if (local) {
            Files.createDirectories(path.getParent());
            bytes = localKey(path);
        } else {
            throw new IllegalArgumentException("Supply CP_ACCESS_KEY and CP_PASSPORT_KEY for HTTPS, plus CP_ACTIVATION_KEY for resend");
        }
        if (bytes.length != 32) throw new IllegalArgumentException("Expected a 32-byte key");
        return new SecretKeySpec(bytes, "AES");
    }

    private static byte[] localKey(Path path) throws IOException {
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            // A hard link publishes complete bytes atomically and never replaces a concurrent winner.
            Path candidate = Files.createTempFile(path.getParent(), ".key-", ".tmp");
            try {
                restrict(candidate);
                byte[] bytes = new byte[32];
                new SecureRandom().nextBytes(bytes);
                Files.write(candidate, bytes, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                try {
                    Files.createLink(path, candidate);
                } catch (FileAlreadyExistsException concurrentStart) {
                    // Use the winning key, even when another instance created it.
                }
            } finally {
                Files.deleteIfExists(candidate);
            }
        }
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Expected a regular local key file");
        }
        restrict(path);
        try (var in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            return in.readNBytes(33);
        }
    }

    private static void restrict(Path path) throws IOException {
        var posix = Files.getFileAttributeView(path, PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
        if (posix != null) {
            posix.setPermissions(PosixFilePermissions.fromString("rw-------"));
            return;
        }
        var acl = Files.getFileAttributeView(path, AclFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
        if (acl == null) throw new IOException("Private key file permissions unavailable");
        var owner = AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(acl.getOwner())
                .setPermissions(EnumSet.allOf(AclEntryPermission.class)).build();
        acl.setAcl(List.of(owner));
    }

    public String cookieName() { return local ? "rs-refresh-dev" : "__Host-rs-refresh"; }

    public String readCookie(jakarta.servlet.http.HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        return java.util.Arrays.stream(request.getCookies()).filter(c -> cookieName().equals(c.getName()))
                .map(jakarta.servlet.http.Cookie::getValue).findFirst().orElse(null);
    }

    SecretKey access() { return access; }
    public SecretKey passport() { return passport; }
    public SecretKey activation() {
        if (activation == null) throw new IllegalStateException("Activation resend is disabled");
        return activation;
    }
    public String origin() { return origin; }
    public boolean local() { return local; }
}
