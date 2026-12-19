package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.api.AccountApi;
import com.roomscanner.cp.account.api.SessionLookup;
import com.roomscanner.cp.account.repository.IdentityRepository;
import java.time.Clock;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class IdentityQueries {
    @Bean
    SessionLookup sessionLookup(IdentityRepository identities, Clock clock) {
        return new SessionLookup() {
            @Override
            public boolean active(UUID account, UUID family, String role, long version) {
                return identities.active(account, family, role, version, clock.instant());
            }

            @Override
            public boolean canRefresh(UUID account, UUID family, String cookie) {
                return AuthService.wellFormed(cookie) && identities.refresh(AuthService.digest(cookie))
                        .filter(r -> !r.revoked() && r.expiry().isAfter(clock.instant())
                                && r.owner().equals(account) && r.family().equals(family)).isPresent();
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(AccountApi.class)
    AccountApi accountApi(IdentityRepository identities) {
        return identities::recipient;
    }
}
