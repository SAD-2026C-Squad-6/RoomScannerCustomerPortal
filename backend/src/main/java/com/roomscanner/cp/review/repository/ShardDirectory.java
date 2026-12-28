package com.roomscanner.cp.review.repository;

import static com.roomscanner.cp.review.api.ReviewReadErrorCode.*;

import com.roomscanner.cp.review.api.ReviewReadException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Repository
@Profile("reviews")
public class ShardDirectory {
    private final JdbcTemplate core;
    private final String user;
    private final String password;
    private final boolean seed;
    private final Map<Integer, Pool> pools = new ConcurrentHashMap<>();

    public ShardDirectory(JdbcTemplate core, @Value("${REVIEW_DB_USER}") String user,
                          @Value("${REVIEW_DB_PASSWORD}") String password,
                          @Value("${cp.review.seed:false}") boolean seed) {
        this.core = core;
        this.user = user;
        this.password = password;
        this.seed = seed;
    }

    private record Endpoint(int number, String host, int port, String database) {}
    private record Pool(Endpoint endpoint, HikariDataSource source, JdbcTemplate db) {}

    public static int bucket(UUID provider) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(provider.toString().getBytes(StandardCharsets.UTF_8));
            return hash[hash.length - 1] & 127;
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public record Route(int number, int mapVersion, boolean writable) {}

    public Route route(UUID provider) {
        return core.query("""
                SELECT b.shard_no,b.map_version,s.status FROM review_bucket_map b
                JOIN review_shard s USING(shard_no) WHERE b.bucket=?
                """, (rs, i) -> new Route(rs.getInt(1), rs.getInt(2), "ACTIVE".equals(rs.getString(3))),
                bucket(provider)).stream().findFirst().orElseThrow(ShardDirectory::unavailable);
    }

    /** One directory snapshot for the whole request, including providers sharing a bucket. */
    public Map<Integer, List<UUID>> groupByShard(List<UUID> providers) {
        var routes = new HashMap<Integer, Integer>();
        core.query("SELECT bucket, shard_no FROM review_bucket_map",
                rs -> { routes.put(rs.getInt(1), rs.getInt(2)); });
        var groups = new HashMap<Integer, List<UUID>>();
        for (var id : providers) {
            Integer shard = routes.get(bucket(id));
            if (shard == null) throw unavailable();
            groups.computeIfAbsent(shard, ignored -> new ArrayList<>()).add(id);
        }
        return groups;
    }

    public List<Integer> writableShards() {
        return core.queryForList("SELECT shard_no FROM review_shard WHERE status='ACTIVE'", Integer.class);
    }

    public <T> T read(int shard, Function<JdbcTemplate, T> operation) {
        return transact(shard, true, operation);
    }

    public <T> T write(int shard, Function<JdbcTemplate, T> operation) {
        return transact(shard, false, operation);
    }

    private <T> T transact(int shard, boolean readOnly, Function<JdbcTemplate, T> operation) {
        var endpoint = core.query("""
                SELECT shard_no,host,port,database_name FROM review_shard
                WHERE shard_no=? AND (status='ACTIVE' OR ?)
                """, (rs, i) -> new Endpoint(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getString(4)),
                shard, readOnly).stream().findFirst().orElseThrow(ShardDirectory::unavailable);
        Pool pool = pools.computeIfAbsent(shard, n -> connect(endpoint));
        // Endpoint moves require an operator restart. Never send a query to a retired pool.
        if (!endpoint.equals(pool.endpoint())) throw unavailable();
        var tx = new TransactionTemplate(new DataSourceTransactionManager(pool.source()));
        tx.setReadOnly(readOnly);
        tx.setTimeout(8);
        if (readOnly) tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        return tx.execute(status -> operation.apply(pool.db()));
    }

    private Pool connect(Endpoint endpoint) {
        var config = new HikariConfig();
        config.setJdbcUrl("jdbc:postgresql://" + endpoint.host() + ":" + endpoint.port() + "/"
                + endpoint.database() + "?connectTimeout=2&socketTimeout=6");
        config.setUsername(user);
        config.setPassword(password);
        config.setMaximumPoolSize(4);
        config.setMinimumIdle(0);
        config.setConnectionTimeout(2500);
        config.setInitializationFailTimeout(-1);
        var source = new HikariDataSource(config);
        try {
            migrate(source, endpoint.number());
            return new Pool(endpoint, source, new JdbcTemplate(source));
        } catch (RuntimeException failure) {
            source.close();
            throw unavailable();
        }
    }

    /** Creates the tables. With cp.review.seed on, it also loads the test reviews (#138) that belong to this shard. */
    private void migrate(HikariDataSource source, int shard) {
        var flyway = Flyway.configure().dataSource(source)
                .locations("classpath:db/migration/review-shard")
                // As in application.yml: a shard with test reviews also opens when the test data is switched off.
                .ignoreMigrationPatterns("*:future", "repeatable:missing");
        if (seed) {
            flyway.locations("classpath:db/migration/review-shard", "classpath:db/seed/review-shard")
                    .placeholders(Map.of("shard", String.valueOf(shard), "seed_day", seedDay()));
        }
        flyway.load().migrate();
    }

    /** The day (UTC) core first loaded its test bookings, so the reviews fit them. Without test bookings: today. */
    private String seedDay() {
        return core.queryForObject("""
                SELECT coalesce((min(installed_on)::timestamptz AT TIME ZONE 'UTC')::date,
                                (now() AT TIME ZONE 'UTC')::date)::text
                FROM flyway_schema_history WHERE script = 'R__seed_4_bookings.sql' AND success
                """, String.class);
    }

    private static ReviewReadException unavailable() { return new ReviewReadException(REVIEW_READ_UNAVAILABLE); }

    @PreDestroy
    public void close() { pools.values().forEach(pool -> pool.source().close()); }
}
