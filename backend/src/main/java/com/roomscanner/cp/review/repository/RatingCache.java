package com.roomscanner.cp.review.repository;

import com.roomscanner.cp.review.api.*;
import com.roomscanner.cp.review.repository.RatingRepository.Aggregate;
import com.roomscanner.cp.shared.config.RedisConfig;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
@Profile("reviews")
public class RatingCache {
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public RatingCache(@Qualifier(RedisConfig.CACHE) StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    private String key(UUID id, long version) { return "rating:" + id + ":" + version; }

    public Optional<Aggregate> get(UUID id, long version) {
        try {
            String raw = redis.opsForValue().get(key(id, version));
            if (raw == null) return Optional.empty();
            var entry = json.readValue(raw, Aggregate.class);
            long count = entry.overall().count();
            var cats = entry.categories();
            if (id.equals(entry.provider()) && version == entry.version() && valid(entry.overall().average(), count)
                    && validCategory("SERVICE", cats.service(), count)
                    && validCategory("FRIENDLINESS", cats.friendliness(), count)
                    && validCategory("ROOM", cats.room(), count)) return Optional.of(entry);
        } catch (RuntimeException ignored) {
            // Cache is disposable. The caller still has the SQL snapshot.
        }
        return Optional.empty();
    }

    private boolean valid(BigDecimal value, long count) {
        return count == 0 ? value == null : count > 0 && value != null
                && value.compareTo(BigDecimal.ONE) >= 0 && value.compareTo(BigDecimal.valueOf(5)) <= 0;
    }

    private boolean validCategory(String category, SubcategoryStatsDto stats, long count) {
        if (stats.count() != count || !valid(stats.average(), count) || stats.feedback().size() != 6) return false;
        var groups = List.of("LOW","MID","HIGH");
        for (int i=0; i<6; i++) {
            var row = stats.feedback().get(i);
            String group = groups.get(i / 2);
            String code = category + "_" + group + "_" + (1 + i % 2);
            if (!code.equals(row.optionCode()) || !RatingRepository.starGroup(group).equals(row.starGroup())
                    || row.label().isBlank() || row.count() < 0 || row.count() > count
                    || row.percent().compareTo(RatingRepository.percent(row.count(), count)) != 0) return false;
        }
        return true;
    }

    public void put(Aggregate entry) {
        try {
            redis.opsForValue().set(key(entry.provider(), entry.version()), json.writeValueAsString(entry), Duration.ofSeconds(60));
        } catch (RuntimeException ignored) {
            // No effect on the completed SQL read.
        }
    }
}
