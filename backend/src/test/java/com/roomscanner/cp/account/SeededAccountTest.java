package com.roomscanner.cp.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.account.api.AccountApi;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/** Account's expectations of the #30 Flyway seed, with the real dev beans and no replacement rows. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
class SeededAccountTest {

    @Test
    void loginEncoderAcceptsTheDocumentedDevPasswordForEveryLocalAccount(
            @Autowired JdbcTemplate jdbc, @Autowired PasswordEncoder encoder) {
        var hashes = jdbc.queryForList(
                "SELECT password_hash FROM account WHERE auth_method = 'LOCAL'", String.class);
        assertThat(hashes).isNotEmpty();
        for (String hash : hashes) {
            assertThat(encoder.matches("Str0ng!pass", hash)).isTrue();
        }
    }

    @Test
    void notificationRecipientsIncludeOtherActiveCustomersButExcludePendingAndAdmin(
            @Autowired AccountApi accounts) {
        assertThat(accounts.emailOf(UUID.fromString("10000000-0000-4000-8000-000000000001")))
                .contains("liv.parker@example.com");
        assertThat(accounts.emailOf(UUID.fromString("10000000-0000-4000-8000-000000000002")))
                .contains("premium@example.com");
        assertThat(accounts.emailOf(UUID.fromString("10000000-0000-4000-8000-000000000005"))).isEmpty();
        assertThat(accounts.emailOf(UUID.fromString("10000000-0000-4000-8000-000000000008"))).isEmpty();
    }
}
