package com.roomscanner.cp.account.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** All operations run on core. Use ordinary restrictive foreign keys, never cascade business history. */
@Repository
@Profile("google")
public class PendingRegistrations {
    private static final String EXPIRED = """
            a.auth_method='LOCAL' AND a.status='PENDING_ACTIVATION' AND a.activated_at IS NULL AND a.role='CUSTOMER'
            AND EXISTS (SELECT FROM activation_token WHERE account_id=a.account_id)
            AND NOT EXISTS (SELECT FROM activation_token WHERE account_id=a.account_id
                            AND (consumed_at IS NOT NULL OR expires_at>clock_timestamp()))
            AND NOT EXISTS (SELECT FROM sso_identity WHERE account_id=a.account_id)
            AND NOT EXISTS (SELECT FROM refresh_token WHERE account_id=a.account_id)
            AND NOT EXISTS (SELECT FROM pg_constraint WHERE contype='f'
                            AND confrelid IN ('account'::regclass, 'customer'::regclass, 'activation_token'::regclass)
                            AND confdeltype NOT IN ('r','a'))
            """;
    private final JdbcTemplate db;

    public PendingRegistrations(JdbcTemplate db) { this.db = db; }

    public List<UUID> candidates(UUID after) {
        return db.queryForList("SELECT a.account_id FROM account a WHERE " + EXPIRED
                + " AND (?::uuid IS NULL OR a.account_id>?) ORDER BY a.account_id LIMIT 100", UUID.class, after, after);
    }

    public void retireIfExpired(UUID id) {
        var locked = db.queryForList("SELECT account_id FROM account WHERE account_id=? FOR UPDATE SKIP LOCKED",
                UUID.class, id);
        if (locked.isEmpty()) return;
        // A separate statement takes a new snapshot after acquiring the same lock as activation.
        if (db.queryForList("SELECT a.account_id FROM account a WHERE a.account_id=? AND " + EXPIRED,
                UUID.class, id).isEmpty()) return;
        db.update("DELETE FROM activation_token WHERE account_id=?", id);
        db.update("DELETE FROM customer WHERE customer_id=?", id);
        db.update("DELETE FROM account WHERE account_id=?", id);
    }
}
