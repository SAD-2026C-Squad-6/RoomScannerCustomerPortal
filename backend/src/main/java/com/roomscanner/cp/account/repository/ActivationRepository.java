package com.roomscanner.cp.account.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ActivationRepository {
    private final JdbcTemplate db;

    public ActivationRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<UUID> lockPending(String email) {
        return db.query("""
                SELECT account_id FROM account
                WHERE email_normalized=? AND auth_method='LOCAL'
                  AND role='CUSTOMER' AND status='PENDING_ACTIVATION' AND activated_at IS NULL
                FOR UPDATE
                """, (rs, i) -> rs.getObject(1, UUID.class), email).stream().findFirst();
    }

    /** Separate statement after waiting for the account lock, so a concurrent issuance is visible. */
    public boolean recentlyIssued(UUID accountId, Instant now) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (SELECT FROM activation_token WHERE account_id=? AND created_at>?)
                """, Boolean.class, accountId, Timestamp.from(now.minusSeconds(60))));
    }

    public void replace(UUID owner, UUID activationId, byte[] digest, Instant now) {
        // Do not mark superseded links consumed. The cleanup distinguishes expired links from activation.
        db.update("DELETE FROM activation_token WHERE account_id=? AND consumed_at IS NULL", owner);
        db.update("""
                INSERT INTO activation_token (activation_id, account_id, token_hash, created_at, expires_at)
                VALUES (?,?,?,?,?)
                """, activationId, owner, digest, Timestamp.from(now), Timestamp.from(now.plusSeconds(86400)));
    }

    public record Pending(UUID owner, String email, byte[] digest) {}

    public Optional<Pending> current(UUID activationId, Instant now) {
        return db.query("""
                SELECT a.account_id, a.email_normalized, t.token_hash
                FROM activation_token t JOIN account a USING (account_id)
                WHERE t.activation_id=? AND t.consumed_at IS NULL AND t.expires_at>?
                  AND a.status='PENDING_ACTIVATION' AND a.auth_method='LOCAL'
                  AND a.role='CUSTOMER' AND a.activated_at IS NULL
                """, (rs, i) -> new Pending(rs.getObject(1, UUID.class), rs.getString(2), rs.getBytes(3)),
                activationId, Timestamp.from(now)).stream().findFirst();
    }
}
