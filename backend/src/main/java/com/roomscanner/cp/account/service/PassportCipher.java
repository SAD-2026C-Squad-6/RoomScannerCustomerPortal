package com.roomscanner.cp.account.service;

import com.roomscanner.cp.shared.security.AccountKeys;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import org.springframework.stereotype.Component;

@Component
class PassportCipher {
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private final AccountKeys keys;
    private final SecureRandom random = new SecureRandom();

    PassportCipher(AccountKeys keys) {
        this.keys = keys;
    }

    byte[] encrypt(UUID owner, String value) {
        if (value == null || value.isBlank()) return null;
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        byte[] data = transform(Cipher.ENCRYPT_MODE, owner, nonce, value.getBytes(StandardCharsets.UTF_8));
        return ByteBuffer.allocate(nonce.length + data.length).put(nonce).put(data).array();
    }

    String masked(UUID owner, byte[] encrypted) {
        if (encrypted == null) return null;
        if (encrypted.length < NONCE_BYTES + TAG_BITS / Byte.SIZE) {
            throw new IllegalStateException("Incomplete passport record");
        }
        var buffer = ByteBuffer.wrap(encrypted);
        byte[] nonce = new byte[NONCE_BYTES];
        buffer.get(nonce);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);
        String text = new String(transform(Cipher.DECRYPT_MODE, owner, nonce, ciphertext), StandardCharsets.UTF_8);
        int length = text.codePointCount(0, text.length());
        // A very short value would otherwise reveal the whole credential.
        if (length <= 4) return "•".repeat(length);
        return "•".repeat(length - 4) + text.substring(text.offsetByCodePoints(0, length - 4));
    }

    private byte[] transform(int mode, UUID owner, byte[] nonce, byte[] data) {
        try {
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, keys.passport(), new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(owner.toString().getBytes(StandardCharsets.US_ASCII));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Passport protection unavailable", ex);
        }
    }
}
