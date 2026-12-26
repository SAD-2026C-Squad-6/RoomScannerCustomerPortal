package com.roomscanner.cp.account.service;

import com.roomscanner.cp.shared.security.AccountKeys;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import org.springframework.stereotype.Component;

/** Reproduce a one-use secret only inside Account. An outbox row contains just the random activation ID. */
@Component
class ActivationLinks {
    private final AccountKeys keys;

    ActivationLinks(AccountKeys keys) {
        this.keys = keys;
    }

    String token(UUID id, UUID owner, String email) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(keys.activation());
            byte[] data = ("activation-v1:" + id + ":" + owner + ":" + email).getBytes(StandardCharsets.UTF_8);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Activation signing unavailable", failure);
        }
    }
}
