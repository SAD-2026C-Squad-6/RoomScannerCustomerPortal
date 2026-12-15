package com.roomscanner.cp.account.repository;

import com.roomscanner.cp.shared.config.ConditionalOnDevCustomer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads the shared seed, never creates an account or modifies the schema. */
@Repository
@ConditionalOnDevCustomer
public class DevCustomerRepository {

    private final JdbcClient jdbc;

    public DevCustomerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UUID> findActiveCustomer(UUID accountId, String email) {
        return jdbc.sql("""
                SELECT c.customer_id
                  FROM account a JOIN customer c ON c.customer_id = a.account_id
                 WHERE a.account_id = :accountId AND a.email_normalized = :email
                   AND a.role = 'CUSTOMER' AND a.auth_method = 'LOCAL'
                   AND a.status = 'ACTIVE' AND a.activated_at IS NOT NULL
                """)
                .param("accountId", accountId)
                .param("email", email)
                .query(UUID.class)
                .optional();
    }
}
