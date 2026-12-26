package com.roomscanner.cp.shared.security;

import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component("authSecurityState")
public class AuthRedis {
    // Each script executes atomically on the dedicated Auth instance. Redis supplies one shared time.
    private static final DefaultRedisScript<Long> WINDOW = new DefaultRedisScript<>("""
            local time = redis.call('TIME')
            local now = time[1]*1000 + math.floor(time[2]/1000)
            local mode = ARGV[1]
            if mode ~= 'source' then
                local ttl = redis.call('PTTL',KEYS[2])
                if ttl > 0 then return ttl end
                if mode == 'check' then return 0 end
                if mode == 'success' then redis.call('DEL',KEYS[1]) return 0 end
            end
            redis.call('ZREMRANGEBYSCORE',KEYS[1],'-inf',now-60000)
            if mode == 'source' and redis.call('ZCARD',KEYS[1]) >= 20 then
                local first = redis.call('ZRANGE',KEYS[1],0,0,'WITHSCORES')
                return tonumber(first[2])+60000-now
            end
            redis.call('ZADD',KEYS[1],now,ARGV[2])
            redis.call('PEXPIRE',KEYS[1],60000)
            if mode == 'failure' and redis.call('ZCARD',KEYS[1]) >= 5 then
                redis.call('SET',KEYS[2],'1','PX',900000)
                redis.call('DEL',KEYS[1])
                return 900000
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final Clock clock;

    public AuthRedis(@Qualifier(RedisConfig.AUTH) StringRedisTemplate redis, Clock clock) {
        this.redis = redis;
        this.clock = clock;
    }

    public void ensureAvailable() {
        redis.hasKey("auth:availability");
    }

    /** Quota namespaces are independent of the controllers enabled in this deployment. */
    public enum Operation {
        REGISTER, ACTIVATE, RESEND, LOGIN, REFRESH,
        GOOGLE_START, GOOGLE_EXCHANGE
    }

    // Independent windows. A burst of registrations must not exhaust an existing session's refresh budget.
    public void admit(Operation operation, String source) {
        String key = operation.name().toLowerCase(Locale.ROOT) + "-source:" + source;
        long wait;
        try {
            wait = redis.execute(WINDOW, List.of(key), "source", UUID.randomUUID().toString());
        } catch (DataAccessException ex) {
            // This happens before any write, including refresh rotation.
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_DEPENDENCY_UNAVAILABLE",
                    "Service temporarily unavailable.");
        }
        if (wait > 0) {
            String code = operation == Operation.LOGIN ? "LOGIN_RATE_LIMITED" : "AUTH_RATE_LIMITED";
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, code, "Try again later.")
                    .retryAfter(Duration.ofMillis(wait));
        }
    }

    public void check(UUID id) { attempt(id, "check"); }
    public void success(UUID id) { attempt(id, "success"); }
    public void failure(UUID id) { attempt(id, "failure"); }

    private void attempt(UUID id, String mode) {
        long wait = redis.execute(WINDOW, List.of("login-fail:" + id, "login-lock:" + id),
                mode, UUID.randomUUID().toString());
        if (wait > 0) {
            throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED", "Try again later.")
                    .retryAfter(Duration.ofMillis(wait));
        }
    }

    public boolean revoked(UUID id) {
        return Boolean.TRUE.equals(redis.hasKey("revoked:" + id));
    }

    public void revoke(AccessTokens.Verified access) {
        var time = Duration.between(clock.instant(), access.expiry().plusSeconds(30));
        if (time.isPositive()) redis.opsForValue().set("revoked:" + access.tokenId(), "1", time);
    }
}
