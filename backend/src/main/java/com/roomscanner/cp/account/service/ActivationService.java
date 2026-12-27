package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.dto.ActivationResend;
import com.roomscanner.cp.account.repository.ActivationRepository;
import com.roomscanner.cp.eventnotification.api.ActivationQueueApi;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.AuthRedis;
import jakarta.validation.Validator;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class ActivationService implements ActivationInternalApi {
    private final AuthRedis redis;
    private final ActivationRepository activations;
    private final ActivationQueueApi queue;
    private final ActivationLinks links;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final Validator validator;
    private final EmailSender sender;
    private final boolean deliveryEnabled;

    ActivationService(AuthRedis redis, ActivationRepository activations, ActivationQueueApi queue,
                      ActivationLinks links, TransactionTemplate tx, Clock clock, Validator validator,
                      EmailSender sender, @Value("${cp.notifications.activation-enabled:false}") boolean deliveryEnabled) {
        this.sender = sender;
        this.deliveryEnabled = deliveryEnabled;
        this.validator = validator;
        this.redis = redis;
        this.activations = activations;
        this.queue = queue;
        this.links = links;
        this.tx = tx;
        this.clock = clock;
    }

    @Override
    public void resend(ActivationResend request, String source) {
        redis.admit(AuthRedis.Operation.RESEND, source);
        String email = AccountValidation.normalize(request == null ? null : request.email());
        // Preserve every registration-accepted address as well as standard existing SSO/seed addresses.
        if (email.length() > 254 || (!AccountValidation.validLocalEmail(email)
                && !validator.validate(new ActivationResend(email)).isEmpty())) {
            throw AccountValidation.invalid("email", "invalid");
        }
        // Check before the account lookup. Leave the previous link valid even for an old pending account.
        if (!deliveryEnabled || sender.deliveryUnconfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_DEPENDENCY_UNAVAILABLE",
                    "Activation delivery is unavailable.");
        }
        var prepared = new AtomicBoolean();
        try {
            tx.executeWithoutResult(status -> {
                var pending = activations.lockPending(email);
                if (pending.isEmpty()) return;
                var owner = pending.get();
                var now = clock.instant();
                if (activations.recentlyIssued(owner, now)) return;
                UUID id = UUID.randomUUID();
                String token = links.token(id, owner, email);
                activations.replace(owner, id, AuthService.digest(token), now);
                queue.enqueue(id);
                prepared.set(true);
            });
        } catch (DataAccessException | TransactionException failure) {
            // A lost commit acknowledgement may mean the email is queued. Never invite an immediate retry.
            if (!prepared.get()) throw failure;
        }
    }
}
