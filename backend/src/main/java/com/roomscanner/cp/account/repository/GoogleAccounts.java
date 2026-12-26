package com.roomscanner.cp.account.repository;

import com.roomscanner.cp.account.dto.GoogleData.Signup;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("google")
public class GoogleAccounts {
    private final JdbcTemplate db;

    public GoogleAccounts(JdbcTemplate db) { this.db = db; }

    public Optional<UUID> resolve(String subject) {
        return db.query("SELECT account_id FROM sso_identity WHERE provider='GOOGLE' AND provider_subject=?",
                (rs, i) -> rs.getObject(1, UUID.class), subject).stream().findFirst();
    }

    public boolean phoneTaken(String phone) {
        return Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM account WHERE phone_e164=?)",
                Boolean.class, phone));
    }

    public boolean lockCountry(String code) {
        return !db.queryForList("SELECT country_code FROM country WHERE country_code=? FOR KEY SHARE",
                String.class, code).isEmpty();
    }

    public boolean create(UUID id, String email, Signup form) {
        int count = db.update("""
                INSERT INTO account(account_id,email_normalized,calling_code,national_number,auth_method,role,status,activated_at)
                VALUES(?,?,?,?,'SSO','CUSTOMER','ACTIVE',now()) ON CONFLICT DO NOTHING
                """, id, email, form.phone().callingCode(), form.phone().number());
        if (count == 0) return false;
        db.update("INSERT INTO customer(customer_id,residence_country_code,birthday) VALUES(?,?,?)",
                id, form.countryOfResidence(), form.birthday());
        return true;
    }

    public boolean link(UUID id, String subject, String email) {
        return db.update("""
                INSERT INTO sso_identity(account_id,provider,provider_subject,email_at_link)
                VALUES(?,'GOOGLE',?,?) ON CONFLICT DO NOTHING
                """, id, subject, email) == 1;
    }
}
