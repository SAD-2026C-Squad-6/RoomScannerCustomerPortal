package com.roomscanner.cp.account.service;

import static com.roomscanner.cp.account.dto.GoogleData.*;
import static com.roomscanner.cp.account.service.AccountValidation.*;
import static org.springframework.http.HttpStatus.*;

import com.roomscanner.cp.account.dto.AccountRequests.Session;
import com.roomscanner.cp.account.repository.GoogleAccounts;
import com.roomscanner.cp.account.repository.GoogleFlows;
import com.roomscanner.cp.account.repository.IdentityRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.security.AccountKeys;
import com.roomscanner.cp.shared.security.AuthRedis;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@Profile("google")
class GoogleSsoService implements GoogleInternalApi {
    private final AuthService sessions;
    private final AuthRedis quota;
    private final GoogleProvider provider;
    private final GoogleFlows flows;
    private final GoogleAccounts google;
    private final IdentityRepository accounts;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final String redirectUri;
    private final String resultUri;
    private final SecureRandom random = new SecureRandom();

    GoogleSsoService(AuthService sessions, AuthRedis quota, GoogleProvider provider, GoogleFlows flows,
                     GoogleAccounts google, IdentityRepository accounts, TransactionTemplate tx,
                     Clock clock, AccountKeys keys) {
        this.sessions = sessions;
        this.quota = quota;
        this.provider = provider;
        this.flows = flows;
        this.google = google;
        this.accounts = accounts;
        this.tx = tx;
        this.clock = clock;
        this.redirectUri = keys.origin() + "/api/auth/sso/google/callback";
        this.resultUri = keys.origin() + "/auth/sso/result";
    }

    private String secret() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Override
    public void requireSignedOut(String cookie) {
        if (AuthService.wellFormed(cookie)
                && guarded(() -> accounts.canRefresh(AuthService.digest(cookie), clock.instant()))) {
            throw conflict();
        }
    }

    @Override
    public Start begin(String source) {
        return guarded(() -> {
            quota.admit(AuthRedis.Operation.GOOGLE_START, source);
            String state = secret();
            String binding = secret();
            var data = new State(secret(), secret(), redirectUri, clock.instant());
            URI location = provider.authorize(state, data);
            flows.start(state, binding, data);
            return new Start(location, binding);
        });
    }

    @Override
    public Callback complete(String state, String binding, String code) {
        return guarded(() -> {
            var data = flows.consumeState(state, binding).orElseThrow(GoogleProvider::failed);
            if (code == null || code.isBlank() || code.length() > 4096 || !redirectUri.equals(data.redirectUri())) {
                throw GoogleProvider.failed();
            }
            Identity verified = provider.exchange(code, data);
            Purpose purpose = google.resolve(verified.subject()).isPresent() ? Purpose.LOGIN : Purpose.REGISTER;
            String email = normalize(verified.email());
            if (purpose == Purpose.REGISTER) {
                if (!verified.verified() || email.isBlank() || email.length() > 254 || email.indexOf(0) >= 0) {
                    throw GoogleProvider.failed();
                }
                if (accounts.emailExists(email)) throw conflict();
            }
            String ticket = secret();
            flows.issue(ticket, binding, purpose, new Ticket(verified.subject(),
                    purpose == Purpose.REGISTER ? email : null, clock.instant()));
            URI location = UriComponentsBuilder.fromUriString(resultUri)
                    .queryParam("ticket",ticket).queryParam("next",purpose).build().toUri();
            return new Callback(location);
        });
    }

    @Override
    public Session login(String ticket, String binding, String source) {
        return guarded(() -> {
            quota.admit(AuthRedis.Operation.GOOGLE_EXCHANGE, source);
            var data = flows.ticket(ticket,binding,Purpose.LOGIN,true).orElseThrow(this::invalidTicket);
            return tx.execute(status -> {
                UUID id = google.resolve(data.subject()).orElseThrow(() ->
                        new ApiException(NOT_FOUND, "SSO_NOT_REGISTERED", "Restart Google sign-in."));
                return issue(id, data.subject());
            });
        });
    }

    private Session issue(UUID id, String subject) {
        var account = accounts.lock(id).filter(a -> "ACTIVE".equals(a.status()) && "CUSTOMER".equals(a.role())
                && a.passwordHash() == null && accounts.googleSubject(id).filter(subject::equals).isPresent())
                .orElseThrow(() -> new ApiException(FORBIDDEN, "SSO_ACCOUNT_UNAVAILABLE", "Account unavailable."));
        return sessions.startGoogleSession(account);
    }

    @Override
    public Registered register(Signup form, String binding, String source) {
        return guarded(() -> {
            quota.admit(AuthRedis.Operation.GOOGLE_EXCHANGE, source);
            check(form, binding, false);
            String number = phone(form.phone());
            country(form.countryOfResidence());
            if (form.birthday() == null) throw invalid("birthday","required");
            if (!accounts.countryExists(form.countryOfResidence())) throw invalid("countryOfResidence","invalid");
            if (google.phoneTaken(number)) {
                check(form, binding, false);
                throw duplicate("phone");
            }
            Ticket data = check(form, binding, true);
            // After this point a rollback burns the ticket. Always restart after an uncertain reply.
            return tx.execute(status -> {
                UUID id = UUID.randomUUID();
                if (!google.lockCountry(form.countryOfResidence())) throw invalidTicket();
                if (google.resolve(data.subject()).isPresent()) throw alreadyLinked();
                if (!google.create(id, data.email(), form)) {
                    if (google.resolve(data.subject()).isPresent()) throw alreadyLinked();
                    if (accounts.emailExists(data.email())) throw conflict();
                    throw new ApiException(CONFLICT,"DUPLICATE_PHONE","Restart Google sign-in.",
                            List.of(new FieldIssue("phone","restart_sso")));
                }
                if (!google.link(id, data.subject(), data.email())) throw alreadyLinked();
                return new Registered(id, issue(id, data.subject()));
            });
        });
    }

    private Ticket check(Signup form, String binding, boolean consume) {
        return flows.ticket(form.ticket(),binding,Purpose.REGISTER,consume).orElseThrow(this::invalidTicket);
    }

    private ApiException invalidTicket() {
        return new ApiException(UNAUTHORIZED, "SSO_TICKET_INVALID", "Restart Google sign-in.");
    }

    private ApiException alreadyLinked() {
        return new ApiException(CONFLICT, "SSO_ALREADY_REGISTERED", "Restart Google sign-in.");
    }

    private ApiException conflict() {
        return new ApiException(CONFLICT, "SSO_ACCOUNT_CONFLICT", "Use the existing sign-in method.");
    }

    private <T> T guarded(Supplier<T> call) {
        try {
            return call.get();
        } catch (ApiException ex) {
            if ("AUTH_DEPENDENCY_UNAVAILABLE".equals(ex.code())) throw GoogleProvider.unavailable();
            throw ex;
        } catch (DataAccessException | TransactionException | tools.jackson.core.JacksonException ex) {
            throw GoogleProvider.unavailable();
        }
    }
}
