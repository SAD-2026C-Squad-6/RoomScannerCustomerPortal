package com.roomscanner.cp.account.repository;

import com.roomscanner.cp.account.dto.AccountRequests.Phone;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProfileRepository {
    public record Row(UUID id, String email, Phone phone, String country, LocalDate birthday, byte[] passport, String key) {}

    private final JdbcTemplate db;

    public ProfileRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<Row> find(UUID id, boolean lock) {
        return db.query("""
                SELECT c.customer_id,a.email_normalized,a.calling_code,a.national_number,
                       c.residence_country_code,c.birthday,c.passport_ciphertext,c.avatar_object_key
                FROM account a JOIN customer c ON a.account_id=c.customer_id
                WHERE c.customer_id=? AND a.role='CUSTOMER' AND a.status='ACTIVE'
                """ + (lock ? " FOR UPDATE OF a,c" : ""), (rs, i) -> new Row(rs.getObject(1, UUID.class),
                rs.getString(2), new Phone(rs.getString(3), rs.getString(4)), rs.getString(5),
                rs.getObject(6, LocalDate.class), rs.getBytes(7), rs.getString(8)), id).stream().findFirst();
    }

    public void phone(UUID id, Phone phone) {
        db.update("UPDATE account SET calling_code=?,national_number=?,updated_at=now() WHERE account_id=?",
                phone.callingCode(), phone.number(), id);
    }

    public void country(UUID id, String country) {
        db.update("UPDATE customer SET residence_country_code=?,updated_at=now() WHERE customer_id=?", country, id);
    }

    public void avatar(UUID id, String key) {
        db.update("UPDATE customer SET avatar_object_key=?,updated_at=now() WHERE customer_id=?", key, id);
    }
}
