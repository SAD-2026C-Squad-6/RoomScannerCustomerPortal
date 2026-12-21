package com.roomscanner.cp.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** Search on a real PostgreSQL: the cities come from the reference-data migration, in every profile. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SearchIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    SearchApi search;

    @Test
    void citiesComeFromTheDatabaseSortedByName() throws Exception {
        mvc.perform(get("/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cities.length()").value(4))
                .andExpect(jsonPath("$.cities[0].cityId").value("VN-HCM"))
                .andExpect(jsonPath("$.cities[0].name").value("Ho Chi Minh City"))
                .andExpect(jsonPath("$.cities[0].countryCode").value("VN"))
                .andExpect(jsonPath("$.cities[0].timeZone").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.cities[3].cityId").value("VN-VTR"));
    }

    @Test
    void givesTheTimeZoneOfAKnownCity() {
        assertThat(search.timeZoneOf("AU-SYD")).isEqualTo(ZoneId.of("Australia/Sydney"));
    }

    @Test
    void anUnknownCityIsNotFound() {
        assertThatThrownBy(() -> search.timeZoneOf("XX-NONE"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
    }
}
