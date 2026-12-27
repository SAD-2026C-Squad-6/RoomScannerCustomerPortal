package com.roomscanner.cp.shared.config;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Two separate Redis servers, each with its own job (BE container diagram):
 * <ul>
 *   <li><b>auth Redis</b>: revoked token ids, login lockout counters, Google sign-in state and tickets.
 *       Saved to disk, so a restart doesn't bring revoked tokens back.</li>
 *   <li><b>cache Redis</b>: rating statistics (60 s). Disposable.</li>
 * </ul>
 * Always inject the template you need by name:
 * <pre>
 * AccountService(@Qualifier(RedisConfig.AUTH) StringRedisTemplate authRedis)
 * </pre>
 * The auth connection is marked {@code @Primary} only so Spring Boot's own Redis setup and health check
 * start; never rely on the unnamed default.
 */
@Configuration(proxyBeanMethods = false)
public class RedisConfig {

    public static final String AUTH = "authRedis";
    public static final String CACHE = "cacheRedis";

    /** Fail fast when a Redis server is down, instead of Lettuce's default 60 s wait. */
    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    @Bean
    @Primary
    LettuceConnectionFactory authRedisConnectionFactory(RedisSettings settings) {
        return connectionFactory(settings.auth());
    }

    @Bean
    LettuceConnectionFactory cacheRedisConnectionFactory(RedisSettings settings) {
        return connectionFactory(settings.cache());
    }

    @Bean(AUTH)
    StringRedisTemplate authRedis(@Qualifier("authRedisConnectionFactory") LettuceConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }

    @Bean(CACHE)
    StringRedisTemplate cacheRedis(@Qualifier("cacheRedisConnectionFactory") LettuceConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }

    private static LettuceConnectionFactory connectionFactory(RedisSettings.Server server) {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(server.host(), server.port());
        config.setPassword(server.password());
        LettuceClientConfiguration client = LettuceClientConfiguration.builder()
                .commandTimeout(TIMEOUT)
                .clientOptions(ClientOptions.builder()
                        .socketOptions(SocketOptions.builder().connectTimeout(TIMEOUT).build())
                        .build())
                .build();
        return new LettuceConnectionFactory(config, client);
    }
}
