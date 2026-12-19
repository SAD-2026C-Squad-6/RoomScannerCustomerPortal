package com.roomscanner.cp.shared.security;

import com.roomscanner.cp.account.api.SessionLookup;
import com.roomscanner.cp.shared.security.AccessTokens.Verified;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("live-notifications")
public class SocketAuthorization {
    private final AccessTokens tokens;
    private final AuthRedis revoked;
    private final SessionLookup sessions;

    public SocketAuthorization(AccessTokens tokens, AuthRedis revoked, SessionLookup sessions) {
        this.tokens = tokens;
        this.revoked = revoked;
        this.sessions = sessions;
    }

    public Verified verify(String token) { return tokens.verify(token); }

    public boolean live(Verified access) {
        // The single CP key is fixed for the lifetime of this process. Restart closes every socket.
        var user = access.user();
        return !tokens.expired(access) && !revoked.revoked(access.tokenId())
                && sessions.active(user.accountId(),user.familyId(),user.role(),access.version())
                && !tokens.expired(access);
    }
}
