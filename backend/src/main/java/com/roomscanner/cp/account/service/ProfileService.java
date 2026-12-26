package com.roomscanner.cp.account.service;

import static com.roomscanner.cp.account.service.AccountValidation.*;

import com.roomscanner.cp.account.dto.ProfileData.*;
import com.roomscanner.cp.account.repository.AvatarStore;
import com.roomscanner.cp.account.repository.IdentityRepository;
import com.roomscanner.cp.account.repository.ProfileRepository;
import com.roomscanner.cp.account.repository.ProfileRepository.Row;
import com.roomscanner.cp.shared.error.ApiException;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.core.exception.SdkException;

@Service
class ProfileService implements ProfileInternalApi {
    private final ProfileRepository profiles;
    private final IdentityRepository identities;
    private final AvatarStore store;
    private final PassportCipher passports;
    private final TransactionTemplate transactions;
    private final AvatarProcessor processor;

    ProfileService(ProfileRepository profiles, IdentityRepository identities, AvatarStore store,
                   PassportCipher passports, TransactionTemplate transactions, AvatarProcessor processor) {
        this.profiles = profiles;
        this.identities = identities;
        this.store = store;
        this.passports = passports;
        this.transactions = transactions;
        this.processor = processor;
    }

    @Override
    public Profile get(UUID owner) {
        return response(find(owner, false));
    }

    private Profile response(Row row) {
        try {
            return new Profile(row.id(), row.email(), row.phone(), row.country(), row.birthday(),
                    passports.masked(row.id(), row.passport()), store.signedUrl(row.key()));
        } catch (SdkException | IllegalStateException ex) {
            throw unavailable();
        }
    }

    @Override
    public Profile update(UUID owner, Update change) {
        if (change.phone() != null) phone(change.phone());
        String code = change.countryOfResidence();
        if (code != null) country(code);
        Row saved;
        try {
            saved = transactions.execute(status -> {
                find(owner, true);
                if (code != null) {
                    if (!identities.countryExists(code)) throw invalid("countryOfResidence", "invalid");
                    profiles.country(owner, code);
                }
                if (change.phone() != null) profiles.phone(owner, change.phone());
                // Capture this update under the lock. URL signing and masking run only after commit.
                return find(owner, false);
            });
        } catch (DuplicateKeyException conflict) {
            throw duplicate("phone");
        }
        return response(saved);
    }

    @Override
    public Avatar upload(UUID owner, Upload file) {
        find(owner, false);
        byte[] jpeg = processor.jpeg(file);
        String key;
        try {
            key = store.put(owner, jpeg);
        } catch (SdkException failure) {
            throw unavailable();
        }
        try {
            return transactions.execute(status -> {
                // Only generated keys are accepted. If commit status is unknown leave both objects intact.
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int outcome) {
                        if (outcome == STATUS_ROLLED_BACK) store.discard(key);
                    }
                });
                String prior = find(owner, true).key();
                String url = store.signedUrl(key);
                profiles.avatar(owner, key);
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() { store.discard(prior); }
                });
                return new Avatar(url);
            });
        } catch (CannotCreateTransactionException failure) {
            // No transaction began, so there is no rollback callback and the key cannot be referenced.
            store.discard(key);
            throw unavailable();
        } catch (SdkException failure) {
            throw unavailable();
        }
    }

    private Row find(UUID id, boolean lock) {
        return profiles.find(id, lock).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Customer profile is unavailable."));
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PROFILE_DEPENDENCY_UNAVAILABLE",
                "The profile service is temporarily unavailable.");
    }
}
