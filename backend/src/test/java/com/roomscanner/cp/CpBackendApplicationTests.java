package com.roomscanner.cp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.account.api.AccountApi;
import com.roomscanner.cp.account.api.DevCustomerLookup;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The whole app on a real PostgreSQL: it starts, Flyway creates the schema, Hibernate accepts it, and the
 * worked example answers through every layer.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CpBackendApplicationTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void countriesComeFromTheDatabaseSortedByName() throws Exception {
        // The list comes from the reference-data migration (#30): all 249 ISO countries.
        mvc.perform(get("/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countries.length()").value(249))
                .andExpect(jsonPath("$.countries[0].code").value("AF"))
                .andExpect(jsonPath("$.countries[0].name").value("Afghanistan"));
    }

    @Test
    void withoutTheDevProfileThereAreTheListsButNoTestRows() {
        // No profile, as in Docker: the migrations run, the seed files (#30) don't.
        assertThat(count("country")).isEqualTo(249);
        assertThat(count("currency")).isEqualTo(3);
        assertThat(count("city")).isEqualTo(20);
        for (String table : List.of("account", "premium_subscription", "regional_event", "booking_order", "notification")) {
            assertThat(count(table)).as(table).isZero();
        }
        // A seed file has no version in Flyway's history; a migration always has one.
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version IS NULL", Integer.class)).isZero();
    }

    @Test
    void defaultProfileHasTheRecipientLookupButNoDevIdentity(@Autowired ApplicationContext context) {
        assertThat(context.getBeansOfType(AccountApi.class)).hasSize(1);
        assertThat(context.getBeansOfType(DevCustomerLookup.class)).isEmpty();
    }

    @Test
    void healthShowsTheCoreDatabaseUp() throws Exception {
        mvc.perform(get("/actuator/health/db"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}
