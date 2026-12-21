package com.roomscanner.cp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.account.repository.Country;
import com.roomscanner.cp.account.repository.CountryRepository;
import java.util.List;
import com.roomscanner.cp.account.api.AccountApi;
import com.roomscanner.cp.account.api.DevCustomerLookup;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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
    CountryRepository countries;

    @Test
    void countriesComeFromTheDatabaseSortedByName() throws Exception {
        countries.saveAll(List.of(new Country("VN", "Vietnam"), new Country("AU", "Australia")));

        mvc.perform(get("/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countries[0].code").value("AU"))
                .andExpect(jsonPath("$.countries[0].name").value("Australia"))
                .andExpect(jsonPath("$.countries[1].code").value("VN"));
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
}
