package com.roomscanner.cp.account.service;

import static com.roomscanner.cp.account.service.AccountValidation.*;

import com.roomscanner.cp.account.dto.AccountRequests.*;
import com.roomscanner.cp.account.repository.IdentityRepository;
import com.roomscanner.cp.account.repository.IdentityRepository.Account;
import com.roomscanner.cp.account.repository.IdentityRepository.Refresh;
import com.roomscanner.cp.shared.email.EmailSender;
import com.roomscanner.cp.shared.email.EmailTemplate;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.AccessTokens;
import com.roomscanner.cp.shared.security.AccountKeys;
import com.roomscanner.cp.shared.security.AuthRedis;
import com.roomscanner.cp.shared.security.AuthRedis.Operation;
import com.roomscanner.cp.shared.security.CurrentPrincipal;
import com.roomscanner.cp.shared.security.SessionEnded;
import org.springframework.context.ApplicationEventPublisher;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class AuthService implements AuthInternalApi {
    private final IdentityRepository accounts;
    private final TransactionTemplate tx;
    private final AuthRedis redis;
    private final PasswordEncoder passwords;
    private final PassportCipher passports;
    private final EmailSender mail;
    private final AccountKeys settings;
    private final AccessTokens tokens;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final SecureRandom random = new SecureRandom();
    private final String dummy;

    AuthService(IdentityRepository accounts, TransactionTemplate tx, AuthRedis redis, PasswordEncoder passwords,
                PassportCipher passports, EmailSender mail, AccountKeys settings, AccessTokens tokens, Clock clock,
                ApplicationEventPublisher events) {
        this.events = events;
        this.accounts = accounts;
        this.tx = tx;
        this.redis = redis;
        this.passwords = passwords;
        this.passports = passports;
        this.mail = mail;
        this.settings = settings;
        this.tokens = tokens;
        this.clock = clock;
        this.dummy = passwords.encode(opaque());
    }

    @Override
    public Registration register(Register request, String source) {
        redis.admit(Operation.REGISTER, source);
        String email = registration(request);
        if (!accounts.countryExists(request.countryOfResidence())) throw invalid("countryOfResidence", "invalid");
        UUID id = UUID.randomUUID();
        String activation = opaque();
        String hash = passwords.encode(request.password());
        byte[] passport = passports.encrypt(id, request.passportNumber());
        tx.executeWithoutResult(status -> {
            if (!accounts.register(id, email, request, hash, passport, digest(activation), clock.instant())) {
                throw duplicate(accounts.emailExists(email) ? "email" : "phone");
            }
        });
        // Send only a committed link. A delivery failure does not release the reserved identity.
        try {
            mail.send(email, EmailTemplate.ACCOUNT_ACTIVATION,
                    Map.of("activationUrl", settings.origin() + "/activate?token=" + activation));
        } catch (RuntimeException unavailable) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_DEPENDENCY_UNAVAILABLE",
                    "Registration saved. Activation email delivery is unconfirmed.");
        }
        return new Registration(id, "PENDING_ACTIVATION");
    }

    @Override
    public Registration activate(String token, String source) {
        redis.admit(Operation.ACTIVATE, source);
        if (!wellFormed(token)) throw badLink();
        byte[] hash = digest(token);
        return tx.execute(status -> {
            UUID id = accounts.activationOwner(hash).orElseThrow(AuthService::badLink);
            accounts.lock(id).orElseThrow(AuthService::badLink);
            if (!accounts.activate(id, hash, clock.instant())) throw badLink();
            return new Registration(id, "ACTIVE");
        });
    }

    @Override
    public Session login(Login request, String source) {
        redis.admit(Operation.LOGIN, source);
        String username = normalize(request.identifier());
        if (username.isEmpty() || username.length() > 254) throw invalid("identifier", "invalid");
        if (!username.contains("@")) username = phone(new Phone(request.callingCode(), username));
        if (request.password() == null || request.password().length() > 1024) throw invalid("password", "invalid");
        String identifier = username;
        Account account = accounts.lookup(identifier).orElse(null);
        if (account == null || account.passwordHash() == null || "DISABLED".equals(account.status())) {
            passwords.matches(request.password(), dummy);
            throw badLogin();
        }
        redis.check(account.id());
        if (!passwords.matches(request.password(), account.passwordHash())) {
            redis.failure(account.id());
            throw badLogin();
        }
        if ("PENDING_ACTIVATION".equals(account.status())) {
            redis.check(account.id());
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVATED", "Activate your account first.");
        }
        return tx.execute(status -> {
            Account locked = accounts.lock(account.id()).orElseThrow(AuthService::badLogin);
            if (!account.equals(locked) || !"ACTIVE".equals(locked.status())
                    || accounts.lookup(identifier).filter(locked::equals).isEmpty()) throw badLogin();
            redis.success(account.id());
            Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
            return issue(locked, UUID.randomUUID(), now, now.plus(7, ChronoUnit.DAYS), null);
        });
    }

    @Override
    public Session refresh(String cookie, String source) {
        redis.admit(Operation.REFRESH, source);
        if (!wellFormed(cookie)) throw badRefresh();
        byte[] hash = digest(cookie);
        Session next = tx.execute(status -> {
            try {
                return rotate(hash);
            } catch (DataAccessException unavailable) {
                // Only failures inside this callback are known to precede commit.
                // Throwing rolls back even if the replacement was already inserted.
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_DEPENDENCY_UNAVAILABLE",
                        "Refresh did not complete. Please try again.");
            }
        });
        // Commit reuse revocation before raising the 401.
        if (next == null) throw badRefresh();
        return next;
    }

    private Session rotate(byte[] hash) {
        Refresh first = accounts.refresh(hash).orElseThrow(AuthService::badRefresh);
        Account owner = accounts.lock(first.owner()).orElseThrow(AuthService::badRefresh);
        Refresh current = accounts.refresh(hash).orElseThrow(AuthService::badRefresh);
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        if (current.replaced()) {
            accounts.revoke(owner.id(), current.family(), now);
            return null;
        }
        if (current.revoked() || !current.expiry().isAfter(now) || !"ACTIVE".equals(owner.status())) {
            throw badRefresh();
        }
        redis.ensureAvailable();
        accounts.revoke(owner.id(), current.family(), now);
        return issue(owner, current.family(), now, current.expiry(), current.id());
    }

    /** Called only inside the account transaction, after a locked Google identity check. */
    Session startGoogleSession(Account account) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        return issue(account, UUID.randomUUID(), now, now.plus(7, ChronoUnit.DAYS), null);
    }

    private Session issue(Account account, UUID family, Instant now, Instant expiry, UUID prior) {
        UUID id = UUID.randomUUID();
        String raw = opaque();
        accounts.issue(id, account.id(), family, digest(raw), now, expiry);
        if (prior != null) accounts.link(prior, id);
        String googleSubject = account.passwordHash() == null
                ? accounts.googleSubject(account.id()).orElseThrow(AuthService::badRefresh) : null;
        var access = tokens.issue(new CurrentPrincipal(account.id(), account.role(), family),
                account.version(), expiry, googleSubject);
        return new Session(new Credentials(access.value(), "Bearer", access.lifetime(), account.role()), raw, expiry);
    }

    @Override
    public boolean logout(AccessTokens.Verified access, String cookie) {
        var user = access.user();
        boolean clear = Boolean.TRUE.equals(tx.execute(status -> {
            Account owner = accounts.lock(user.accountId()).orElseThrow(AccessTokens::invalid);
            if (owner.version() != access.version() || !owner.role().equals(user.role())
                    || !"ACTIVE".equals(owner.status())) throw AccessTokens.invalid();
            accounts.revoke(owner.id(), user.familyId(), clock.instant());
            return wellFormed(cookie) && accounts.refresh(digest(cookie))
                    .filter(r -> owner.id().equals(r.owner()) && user.familyId().equals(r.family())).isPresent();
        }));
        // A retry can repair Redis after a committed SQL logout, but cannot authorize a business call.
        events.publishEvent(new SessionEnded(user.accountId(), user.familyId()));
        redis.revoke(access);
        return clear;
    }

    private String opaque() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static boolean wellFormed(String raw) {
        return raw != null && raw.matches("[A-Za-z0-9_-]{43}");
    }

    static byte[] digest(String raw) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.US_ASCII));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException badLink() {
        return new ApiException(HttpStatus.BAD_REQUEST, "ACTIVATION_TOKEN_INVALID", "Invalid or expired activation link.");
    }

    private static ApiException badLogin() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid login details.");
    }

    private static ApiException badRefresh() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_INVALID", "Please sign in again.");
    }
}
