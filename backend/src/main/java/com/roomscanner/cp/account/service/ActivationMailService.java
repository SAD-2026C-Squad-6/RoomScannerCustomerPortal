package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.api.ActivationMailApi;
import com.roomscanner.cp.account.repository.ActivationRepository;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.email.EmailTemplate;
import com.roomscanner.cp.shared.security.AccountKeys;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
class ActivationMailService implements ActivationMailApi {
    private final ActivationRepository activations;
    private final ActivationLinks links;
    private final AccountKeys keys;
    private final EmailSender sender;
    private final Clock clock;

    ActivationMailService(ActivationRepository activations, ActivationLinks links, AccountKeys keys,
                          EmailSender sender, Clock clock) {
        this.activations = activations;
        this.links = links;
        this.keys = keys;
        this.sender = sender;
        this.clock = clock;
    }

    @Override
    public boolean sendIfCurrent(UUID id) {
        var pending = activations.current(id, clock.instant()).orElse(null);
        if (pending == null) return false;
        String token = links.token(id, pending.owner(), pending.email());
        if (!MessageDigest.isEqual(pending.digest(), AuthService.digest(token))) {
            throw new IllegalStateException("Activation key mismatch");
        }
        if (sender.deliveryUnconfigured()) throw new IllegalStateException("Activation delivery is unavailable");
        sender.send(pending.email(), EmailTemplate.ACCOUNT_ACTIVATION,
                Map.of("activationUrl", keys.origin() + "/activate?token=" + token));
        return true;
    }
}
