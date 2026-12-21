package com.roomscanner.cp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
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
    void healthShowsTheCoreDatabaseUp() throws Exception {
        mvc.perform(get("/actuator/health/db"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
