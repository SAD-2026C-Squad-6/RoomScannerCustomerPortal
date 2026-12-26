package com.roomscanner.cp.review.repository;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The local Compose overlay provisions the #32 directory once. Existing routes belong to the operator. */
@Component
@Profile("reviews")
@ConditionalOnProperty(name = "cp.review.local.directory", havingValue = "true")
class LocalReviewDirectory implements ApplicationRunner {
    private final JdbcTemplate core;
    private final String database;

    LocalReviewDirectory(JdbcTemplate core, @Value("${REVIEW_DB_NAME}") String database) {
        this.core = core;
        this.database = database;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        core.execute("LOCK TABLE review_shard, review_bucket_map IN SHARE ROW EXCLUSIVE MODE");
        if (Boolean.TRUE.equals(core.queryForObject("SELECT EXISTS (SELECT 1 FROM review_shard)", Boolean.class))) {
            return;
        }
        for (int number : List.of(0, 1)) {
            core.update("""
                    INSERT INTO review_shard(shard_no, host, port, database_name, status)
                    VALUES (?, ?, 5432, ?, 'ACTIVE')
                    """, number, "review-shard-" + (number + 1), database);
        }
        core.update("""
                INSERT INTO review_bucket_map(bucket, shard_no, map_version)
                SELECT i, i/64, 1 FROM generate_series(0,127) i
                """);
    }
}
