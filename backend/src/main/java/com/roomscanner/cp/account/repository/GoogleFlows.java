package com.roomscanner.cp.account.repository;

import com.roomscanner.cp.account.dto.GoogleData.*;
import com.roomscanner.cp.shared.config.RedisConfig;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
@Profile("google")
public class GoogleFlows {
    private static final DefaultRedisScript<String> CHECK = new DefaultRedisScript<>("""
            local value = redis.call('GET',KEYS[1])
            if not value or string.sub(value,1,string.len(ARGV[1])) ~= ARGV[1] then return nil end
            if ARGV[2] == 'consume' then redis.call('DEL',KEYS[1]) end
            return string.sub(value,string.len(ARGV[1])+1)
            """, String.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public GoogleFlows(@Qualifier(RedisConfig.AUTH) StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    private static String digest(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public void start(String state, String binding, State data) {
        save("sso-state:", state, binding, "STATE", data);
    }

    public Optional<State> consumeState(String state, String binding) {
        return check("sso-state:", state, binding, "STATE", true, State.class);
    }

    public void issue(String ticket, String binding, Purpose purpose, Ticket data) {
        save("sso-ticket:", ticket, binding, purpose.name(), data);
    }

    public Optional<Ticket> ticket(String raw, String binding, Purpose purpose, boolean consume) {
        return check("sso-ticket:", raw, binding, purpose.name(), consume, Ticket.class);
    }

    private void save(String namespace, String token, String binding, String purpose, Object data) {
        String record = digest(binding) + ":" + purpose + ":" + json.writeValueAsString(data);
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(namespace + digest(token), record, Duration.ofMinutes(10)))) {
            throw new org.springframework.dao.DataAccessResourceFailureException("Unable to save sign-in state");
        }
    }

    private <T> Optional<T> check(String namespace, String token, String binding, String purpose,
                                  boolean consume, Class<T> type) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}") || binding == null
                || !binding.matches("[A-Za-z0-9_-]{43}")) return Optional.empty();
        String value = redis.execute(CHECK, List.of(namespace + digest(token)), digest(binding) + ":" + purpose + ":",
                consume ? "consume" : "peek");
        return value == null ? Optional.empty() : Optional.of(json.readValue(value, type));
    }
}
