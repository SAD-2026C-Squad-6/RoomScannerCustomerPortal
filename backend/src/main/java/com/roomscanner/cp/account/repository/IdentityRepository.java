package com.roomscanner.cp.account.repository;

import com.roomscanner.cp.account.dto.AccountRequests.Register;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class IdentityRepository {
    private final JdbcTemplate db;

    public IdentityRepository(JdbcTemplate db) {
        this.db = db;
    }

    public record Account(UUID id, String status, String role, long version, String passwordHash) {}
    public record Refresh(UUID id, UUID owner, UUID family, Instant expiry, boolean revoked, boolean replaced) {}

    public boolean countryExists(String code) {
        return Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS (SELECT FROM country WHERE country_code = ?)", Boolean.class, code));
    }

    public boolean emailExists(String email) {
        return Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS (SELECT FROM account WHERE email_normalized = ?)", Boolean.class, email));
    }

    public boolean register(UUID id, String email, Register r, String hash, byte[] passport,
                            byte[] activation, Instant start) {
        int count = db.update("""
                INSERT INTO account(account_id, email_normalized, calling_code, national_number, password_hash,
                                    role, auth_method, status)
                VALUES (?,?,?,?,?,'CUSTOMER','LOCAL','PENDING_ACTIVATION') ON CONFLICT DO NOTHING
                """, id, email, r.phone().callingCode(), r.phone().number(), hash);
        if (count == 0) return false;
        db.update("""
                INSERT INTO customer(customer_id, residence_country_code, birthday, passport_ciphertext)
                VALUES (?,?,?,?)
                """, id, r.countryOfResidence(), r.birthday(), passport);
        db.update("INSERT INTO activation_token(account_id, token_hash, created_at, expires_at) VALUES (?,?,?,?)",
                id, activation, Timestamp.from(start), Timestamp.from(start.plusSeconds(86400)));
        return true;
    }

    public Optional<UUID> activationOwner(byte[] hash) {
        return db.query("SELECT account_id FROM activation_token WHERE token_hash = ?",
                (rs, i) -> rs.getObject(1, UUID.class), hash).stream().findFirst();
    }

    /** Caller holds the account row lock. Invalidate all other links in the same transaction. */
    public boolean activate(UUID id, byte[] digest, Instant now) {
        Timestamp time = Timestamp.from(now);
        if (db.update("""
                UPDATE account SET status='ACTIVE', activated_at=?, updated_at=?
                WHERE account_id=? AND status='PENDING_ACTIVATION' AND auth_method='LOCAL'
                AND EXISTS (SELECT FROM activation_token WHERE account_id=? AND token_hash=?
                            AND consumed_at IS NULL AND expires_at>?)
                """, time, time, id, id, digest, time) != 1) return false;
        db.update("UPDATE activation_token SET consumed_at=? WHERE account_id=? AND consumed_at IS NULL", time, id);
        return true;
    }

    public Optional<Account> lookup(String identifier) {
        return account("email_normalized=? OR phone_e164=?", identifier, identifier);
    }

    public Optional<Account> lock(UUID id) {
        return account("account_id=? FOR UPDATE", id);
    }

    private Optional<Account> account(String predicate, Object... params) {
        return db.query("SELECT account_id,status,role,auth_version,password_hash FROM account WHERE " + predicate,
                (rs, i) -> new Account(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
                        rs.getLong(4), rs.getString(5)), params).stream().findFirst();
    }

    public Optional<String> googleSubject(UUID id) {
        return db.query("""
                SELECT s.provider_subject FROM sso_identity s JOIN account a USING(account_id)
                WHERE s.account_id=? AND s.provider='GOOGLE' AND a.auth_method='SSO' AND a.role='CUSTOMER'
                """, (rs, i) -> rs.getString(1), id).stream().findFirst();
    }

    public Optional<String> recipient(UUID id) {
        return db.query("""
                SELECT a.email_normalized FROM account a JOIN customer c ON a.account_id=c.customer_id
                WHERE a.account_id=? AND a.role='CUSTOMER' AND a.status='ACTIVE'
                """, (rs, i) -> rs.getString(1), id).stream().findFirst();
    }

    /** Google may start only when the browser has no refreshable session. This read never rotates a token. */
    public boolean canRefresh(byte[] digest, Instant now) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM refresh_token r JOIN account a USING(account_id)
                    WHERE r.token_hash=? AND r.revoked_at IS NULL AND r.replaced_by_id IS NULL
                      AND r.expires_at>? AND a.status='ACTIVE'
                      AND (a.password_hash IS NOT NULL OR
                           (a.auth_method='SSO' AND a.role='CUSTOMER' AND EXISTS (
                              SELECT 1 FROM sso_identity i WHERE i.account_id=a.account_id AND i.provider='GOOGLE')))
                )
                """, Boolean.class, digest, Timestamp.from(now)));
    }

    public Optional<Refresh> refresh(byte[] digest) {
        return db.query("""
                SELECT refresh_token_id,account_id,family_id,expires_at,revoked_at,replaced_by_id
                FROM refresh_token WHERE token_hash=?
                """, (rs, i) -> new Refresh(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                rs.getObject(3, UUID.class), rs.getTimestamp(4).toInstant(), rs.getObject(5) != null,
                rs.getObject(6) != null), digest).stream().findFirst();
    }

    public void issue(UUID token, UUID account, UUID family, byte[] hash, Instant now, Instant expiry) {
        db.update("""
                INSERT INTO refresh_token(refresh_token_id,account_id,family_id,token_hash,issued_at,expires_at)
                VALUES (?,?,?,?,?,?)
                """, token, account, family, hash, Timestamp.from(now), Timestamp.from(expiry));
    }

    public void link(UUID prior, UUID successor) {
        db.update("UPDATE refresh_token SET replaced_by_id=? WHERE refresh_token_id=?", successor, prior);
    }

    public void revoke(UUID owner, UUID family, Instant now) {
        db.update("""
                UPDATE refresh_token SET revoked_at=?
                WHERE account_id=? AND family_id=? AND revoked_at IS NULL
                """, Timestamp.from(now), owner, family);
    }

    public boolean active(UUID account, UUID family, String role, long version, Instant now) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (SELECT FROM account a JOIN refresh_token r USING(account_id)
                WHERE a.account_id=? AND a.role=? AND a.auth_version=? AND a.status='ACTIVE'
                AND r.family_id=? AND r.revoked_at IS NULL AND r.expires_at>?)
                """, Boolean.class, account, role, version, family, Timestamp.from(now)));
    }
}
