package com.roomscanner.cp.review.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.review.repository.RatingCache;
import com.roomscanner.cp.review.repository.RatingRepository;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

class ReviewResilienceTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void redisFailureIsAMissAndBestEffortFill() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("test outage"));
        var cache = new RatingCache(redis, mapper);
        var id = UUID.randomUUID();
        assertThat(cache.get(id, 25)).isEmpty();
        cache.put(new RatingRepository.Aggregate(id, 25, null, null));
        verify(redis, times(2)).opsForValue();
    }

    @Test
    void continuationExpiresAtFifteenMinutes() {
        var clock = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        var first = new ReviewCursors(key, clock, mapper);
        String cursor = first.issue("scope", 3, clock.instant(), UUID.randomUUID());
        assertThat(first.read(cursor, "scope").version()).isEqualTo(3);
        var later = new ReviewCursors(key, Clock.offset(clock, Duration.ofMinutes(15)), mapper);
        assertThatThrownBy(() -> later.read(cursor, "scope")).isInstanceOfSatisfying(ReviewReadException.class,
                ex -> assertThat(ex.code()).isEqualTo(ReviewReadErrorCode.INVALID_CURSOR));
    }
}
