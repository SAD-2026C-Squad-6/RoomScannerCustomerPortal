package com.roomscanner.cp.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.TestcontainersConfiguration;
import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** Exercise Flyway's real PostgreSQL tables without depending on the dev seed loader. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class AccountMigrationTest {

    private static final UUID A1 = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String EMAIL = "liv.parker@example.com";

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void insertCustomer() {
        jdbc.update("""
                INSERT INTO account (account_id, email_normalized, calling_code, national_number,
                                     auth_method, password_hash, role, status, activated_at)
                VALUES (?, ?, '+84', '912345678', 'LOCAL', '$argon2id$test-only', 'CUSTOMER', 'ACTIVE', now())
                """, A1, EMAIL);
        jdbc.update("""
                INSERT INTO customer (customer_id, residence_country_code, birthday)
                VALUES (?, 'AU', DATE '2000-02-29')
                """, A1);
    }

    @Test
    void devLookupCanReadTheProfileAndThePhoneIsRegeneratedOnEdit() {
        var customers = new DevCustomerRepository(JdbcClient.create(jdbc));
        assertThat(customers.findActiveCustomer(A1, EMAIL)).contains(A1);
        assertThat(jdbc.queryForObject("SELECT auth_version FROM account WHERE account_id = ?", Long.class, A1))
                .isEqualTo(1L);
        assertThat(phone()).isEqualTo("+84912345678");

        jdbc.update("UPDATE account SET calling_code = '+61', national_number = '412345603' WHERE account_id = ?", A1);
        assertThat(phone()).isEqualTo("+61412345603");
    }

    private String phone() {
        return jdbc.queryForObject("SELECT phone_e164 FROM account WHERE account_id = ?", String.class, A1);
    }

    @Test
    void uniqueEmailAlsoCoversPendingAccounts() {
        reject("23505", """
                INSERT INTO account (email_normalized, calling_code, national_number, password_hash, auth_method, role, status)
                VALUES (?, '+61', '412345603', '$argon2id$test-only', 'LOCAL', 'CUSTOMER', 'PENDING_ACTIVATION')
                """, EMAIL);
    }

    @Test
    void twoAccountsCannotShareTheGeneratedPhone() {
        reject("23505", """
                INSERT INTO account (email_normalized, calling_code, national_number, auth_method, role, status, activated_at)
                VALUES ('other@example.com', '+84', '912345678', 'SSO', 'CUSTOMER', 'ACTIVE', now())
                """);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            email_normalized = 'Mixed@example.com' | ck_account_normalized_email
            national_number = '12a'                | ck_account_national_number
            calling_code = '84'                    | ck_account_calling_code
            activated_at = NULL                    | ck_account_active_timestamp
            password_hash = NULL                   | ck_account_method_password
            password_hash = 'plaintext'            | ck_account_password_hash
            auth_method = 'SSO'                    | ck_account_method_password
            auth_method = 'UNKNOWN'                | ck_account_auth_method
            auth_version = 0                       | ck_account_auth_version
            role = 'OWNER'                         | ck_account_role
            status = 'UNKNOWN'                     | ck_account_status
            """)
    void invalidAccountChangesAreRejected(String change, String constraint) {
        rejectCheck(constraint, "UPDATE account SET " + change + " WHERE account_id = ?", A1);
    }

    @Test
    void profileMustReferToAnAccount() {
        reject("23503", "INSERT INTO customer (customer_id, residence_country_code, birthday) VALUES (?, 'AU', CURRENT_DATE)",
                UUID.randomUUID());
    }

    @Test
    void residenceMustReferToACountry() {
        reject("23503", "UPDATE customer SET residence_country_code = 'ZZ' WHERE customer_id = ?", A1);
    }

    @Test
    void aGoogleSubjectCannotIdentifyTwoAccounts() {
        jdbc.update("""
                INSERT INTO account (email_normalized, calling_code, national_number, auth_method, role, status, activated_at)
                VALUES ('first@example.com', '+84', '910001', 'SSO', 'CUSTOMER', 'ACTIVE', now()),
                       ('second@example.com', '+84', '910002', 'SSO', 'CUSTOMER', 'ACTIVE', now())
                """);
        String link = """
                INSERT INTO sso_identity (account_id, provider, provider_subject, email_at_link)
                SELECT account_id, 'GOOGLE', 'subject-1', email_normalized FROM account WHERE email_normalized = ?
                """;
        assertThat(jdbc.update(link, "first@example.com")).isOne();
        reject("23505", link, "second@example.com");
    }

    private void insertUnlinkedGoogleAccount() {
        jdbc.update("""
                INSERT INTO account (email_normalized, calling_code, national_number, auth_method, role, status, activated_at)
                VALUES ('one@example.com', '+84', '910003', 'SSO', 'CUSTOMER', 'ACTIVE', now())
                """);
    }

    private static final String LINK = """
            INSERT INTO sso_identity (account_id, provider, provider_subject, email_at_link)
            SELECT account_id, ?, ?, email_normalized FROM account WHERE email_normalized='one@example.com'
            """;

    @Test
    void onlyOneIdentityPerAccountEvenForDistinctSubjects() {
        insertUnlinkedGoogleAccount();
        assertThat(jdbc.update(LINK, "GOOGLE", "first")).isOne();
        reject("23505", LINK, "GOOGLE", "second");
    }

    @Test
    void ssoRequiresGoogle() {
        insertUnlinkedGoogleAccount();
        rejectCheck("ck_sso_identity_google", LINK, "OTHER", "first");
    }

    @Test
    void multipleActivationLinksMayExistButEachHashIsUnique() {
        String issue = """
                INSERT INTO activation_token (account_id, token_hash, expires_at)
                VALUES (?, sha256(?::bytea), now() + interval '24 hours')
                """;
        jdbc.update(issue, A1, "first");
        jdbc.update(issue, A1, "second");
        reject("23505", issue, A1, "first");
    }

    @Test
    void activationMustExpireAfterCreation() {
        rejectCheck("ck_activation_token_expiry", """
                INSERT INTO activation_token (account_id, token_hash, expires_at)
                VALUES (?, sha256('a'), now())
                """, A1);
    }

    @Test
    void wrongLengthActivationDigestIsRejected() {
        rejectCheck("ck_activation_token_digest", """
                INSERT INTO activation_token (account_id, token_hash, expires_at)
                VALUES (?, 'short-code', now() + interval '24 hours')
                """, A1);
    }

    @Test
    void refreshDigestMustBeExactly32Bytes() {
        rejectCheck("ck_refresh_token_digest", """
                INSERT INTO refresh_token(account_id, family_id, token_hash, expires_at)
                VALUES (?, gen_random_uuid(), ?, now() + interval '7 days')
                """, A1, new byte[31]);
    }

    @Test
    void aTokenCannotReplaceItselfEvenAfterRevocation() {
        UUID id = issueAndRevoke(UUID.randomUUID());
        rejectCheck("ck_refresh_token_rotation", "UPDATE refresh_token SET replaced_by_id=? WHERE refresh_token_id=?", id, id);
    }

    @Test
    void aLiveTokenCannotPointToASuccessor() {
        // Use a revoked sibling, so the FK and unique live-family index both allow the proposed link.
        UUID family = UUID.randomUUID();
        UUID other = issueAndRevoke(family);
        UUID live = issueRefresh(family);
        rejectCheck("ck_refresh_token_rotation", "UPDATE refresh_token SET replaced_by_id=? WHERE refresh_token_id=?", other, live);
    }

    @Test
    void refreshMustExpireAfterIssue() {
        rejectCheck("ck_refresh_token_expiry", """
                INSERT INTO refresh_token(account_id, family_id, token_hash, expires_at)
                VALUES (?, gen_random_uuid(), sha256('test'), now())
                """, A1);
    }

    private void rejectCheck(String constraint, String sql, Object... args) {
        assertThatThrownBy(() -> jdbc.update(sql, args))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().isInstanceOfSatisfying(SQLException.class, failure -> {
                    assertThat(failure.getSQLState()).isEqualTo("23514");
                    assertThat(failure.getMessage()).contains("\"" + constraint + "\"");
                });
    }

    @Test
    void rotationKeepsOneUnrevokedTokenPerSessionAndAllowsAnotherDevice() {
        UUID family = UUID.randomUUID();
        UUID previous = issueAndRevoke(family);
        UUID next = issueRefresh(family);
        assertThat(jdbc.update("UPDATE refresh_token SET replaced_by_id = ? WHERE refresh_token_id = ?", next, previous))
                .isOne();
        issueRefresh(UUID.randomUUID());

        reject("23505", """
                INSERT INTO refresh_token (account_id, family_id, token_hash, expires_at)
                VALUES (?, ?, sha256('another'), now() + interval '7 days')
                """, A1, family);
    }

    @Test
    void twoRevokedTokensCannotClaimTheSameSuccessor() {
        UUID family = UUID.randomUUID();
        UUID first = issueAndRevoke(family);
        UUID second = issueAndRevoke(family);
        UUID successor = issueRefresh(family);

        String link = "UPDATE refresh_token SET replaced_by_id = ? WHERE refresh_token_id = ?";
        assertThat(jdbc.update(link, successor, second)).isOne();
        reject("23505", link, successor, first);
    }

    @Test
    void aReplacementFromADifferentDeviceIsRejected() {
        UUID old = issueRefresh(UUID.randomUUID());
        UUID other = issueRefresh(UUID.randomUUID());
        reject("23503", "UPDATE refresh_token SET revoked_at = now(), replaced_by_id = ? WHERE refresh_token_id = ?",
                other, old);
    }

    @Test
    void rotationCannotExtendTheOriginalSession() {
        UUID family = UUID.randomUUID();
        UUID previous = issueAndRevoke(family);
        UUID next = issueRefresh(family);
        jdbc.update("""
                UPDATE refresh_token SET expires_at = expires_at + interval '1 hour' WHERE refresh_token_id = ?
                """, next);
        reject("23503", "UPDATE refresh_token SET replaced_by_id = ? WHERE refresh_token_id = ?", next, previous);
    }

    @Test
    void refreshDigestsAreUniqueEvenAcrossSessions() {
        UUID existing = issueRefresh(UUID.randomUUID());
        reject("23505", """
                INSERT INTO refresh_token (account_id, family_id, token_hash, expires_at)
                SELECT account_id, gen_random_uuid(), token_hash, expires_at
                FROM refresh_token WHERE refresh_token_id = ?
                """, existing);
    }

    private UUID issueAndRevoke(UUID family) {
        UUID id = issueRefresh(family);
        assertThat(jdbc.update("UPDATE refresh_token SET revoked_at = now() WHERE refresh_token_id = ?", id)).isOne();
        return id;
    }

    private UUID issueRefresh(UUID family) {
        // PostgreSQL now() is stable for the transaction, so rotations share an absolute expiry.
        return jdbc.queryForObject("""
                INSERT INTO refresh_token (account_id, family_id, token_hash, expires_at)
                VALUES (?, ?, sha256(uuid_send(gen_random_uuid())), now() + interval '7 days')
                RETURNING refresh_token_id
                """, UUID.class, A1, family);
    }

    private void reject(String sqlState, String sql, Object... args) {
        assertThatThrownBy(() -> jdbc.update(sql, args))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().isInstanceOfSatisfying(SQLException.class,
                        failure -> assertThat(failure.getSQLState()).isEqualTo(sqlState));
    }
}
