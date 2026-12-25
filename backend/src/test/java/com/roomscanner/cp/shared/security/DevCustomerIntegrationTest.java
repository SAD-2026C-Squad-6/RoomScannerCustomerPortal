package com.roomscanner.cp.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.account.api.AccountApi;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// Only the tables, without the seed data (#30): this test makes its own rows.
@SpringBootTest(properties = {"cp.dev-customer.enabled=true", "spring.flyway.locations=classpath:db/migration/core"})
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
@Transactional
class DevCustomerIntegrationTest {

    private static final String A1 = "10000000-0000-4000-8000-000000000001";
    private static final String A2 = "10000000-0000-4000-8000-000000000002";

    @Autowired
    JdbcClient jdbc;

    @Autowired
    FilterChainProxy security;

    @Autowired
    AccountApi accounts;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new CustomerProbe()).addFilters(security).build();
        // Temporary tables on this test's PostgreSQL connection, independent of future migrations and #30.
        jdbc.sql("""
                CREATE TEMP TABLE account (
                    account_id uuid PRIMARY KEY, email_normalized text, role text, auth_method text,
                    status text, activated_at timestamptz
                ) ON COMMIT DROP
                """).update();
        jdbc.sql("CREATE TEMP TABLE customer (customer_id uuid PRIMARY KEY) ON COMMIT DROP").update();
        jdbc.sql("""
                INSERT INTO account VALUES
                    ('10000000-0000-4000-8000-000000000001','liv.parker@example.com','CUSTOMER','LOCAL','ACTIVE',now())
                """).update();
        jdbc.sql("INSERT INTO customer SELECT account_id FROM account").update();
    }

    @Test
    void notificationsUseTheDatabaseForBothA1AndA2ButOnlyA1IsTheDevIdentity() throws Exception {
        jdbc.sql("""
                INSERT INTO account VALUES
                    ('10000000-0000-4000-8000-000000000002','premium@example.com','CUSTOMER','LOCAL','ACTIVE',now())
                """).update();
        jdbc.sql("INSERT INTO customer VALUES (CAST(:id AS uuid))").param("id", A2).update();
        assertThat(accounts.emailOf(UUID.fromString(A1))).contains("liv.parker@example.com");
        assertThat(accounts.emailOf(UUID.fromString(A2))).contains("premium@example.com");
        mvc.perform(get("/customers/me")).andExpect(jsonPath("$.id").value(A1));
        jdbc.sql("UPDATE account SET status='DISABLED'").update();
        assertThat(accounts.emailOf(UUID.fromString(A2))).isEmpty();
    }

    @Test
    void missingCustomerHasNeitherAnEmailNorADevIdentity() throws Exception {
        jdbc.sql("DELETE FROM customer").update();
        assertThat(accounts.emailOf(UUID.fromString(A1))).isEmpty();
        expectUnavailable();
    }

    @Test
    void springMvcReceivesTheSeedIdAndIgnoresClientOverrides() throws Exception {
        mvc.perform(get("/customers/me").param("customerId", A2).header("X-Role", "ADMIN").header("X-User-Id", A2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(A1))
                .andExpect(jsonPath("$.customer").value(true))
                .andExpect(jsonPath("$.admin").value(false))
                .andExpect(jsonPath("$.premium").value(false));
    }

    @Test
    void explicitCredentialsAndRemoteRequestsNeverFallBackToA1() throws Exception {
        mvc.perform(get("/customers/me").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/customers/me").with(request -> {
            request.setRemoteAddr("192.0.2.10");
            return request;
        })).andExpect(status().isUnauthorized());
    }

    @Test
    void requiresAnActivatedLocalAccountEvenWhenStatusIsActive() throws Exception {
        jdbc.sql("UPDATE account SET activated_at = NULL").update();
        expectUnavailable();
        jdbc.sql("UPDATE account SET activated_at = now(), auth_method = 'SSO'").update();
        expectUnavailable();
    }

    @Test
    void revokedOrMissingCustomerCannotKeepUsingAnEarlierIdentity() throws Exception {
        mvc.perform(get("/customers/me")).andExpect(status().isOk());
        jdbc.sql("UPDATE account SET status = 'DISABLED'").update();
        expectUnavailable();
        jdbc.sql("UPDATE account SET status = 'ACTIVE', role = 'ADMIN'").update();
        expectUnavailable();
        jdbc.sql("UPDATE account SET role = 'CUSTOMER', email_normalized = 'other@example.com'").update();
        expectUnavailable();
        jdbc.sql("UPDATE account SET email_normalized = 'liv.parker@example.com'").update();
        jdbc.sql("DELETE FROM customer").update();
        expectUnavailable();
    }

    private void expectUnavailable() throws Exception {
        mvc.perform(get("/customers/me"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEV_CUSTOMER_UNAVAILABLE"))
                .andExpect(jsonPath("$.details").isEmpty());
    }

    // Only instantiated by standaloneSetup. Keep the probe outside application component scanning.
    @RestController
    private class CustomerProbe {
        @GetMapping("/customers/me")
        Map<String, Object> me(Principal principal, HttpServletRequest request) {
            return Map.of("id", principal.getName(), "customer", request.isUserInRole("CUSTOMER"),
                    "admin", request.isUserInRole("ADMIN"), "premium", request.isUserInRole("PREMIUM"));
        }
    }
}
