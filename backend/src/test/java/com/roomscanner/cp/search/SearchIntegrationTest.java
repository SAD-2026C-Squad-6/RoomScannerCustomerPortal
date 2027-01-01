package com.roomscanner.cp.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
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

    @Autowired
    PartnerClient partner;

    @Autowired
    JdbcClient jdbc;

    @Test
    void citiesComeFromTheDatabaseSortedByName() throws Exception {
        mvc.perform(get("/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cities.length()").value(20))
                .andExpect(jsonPath("$.cities[0].cityId").value("AU-ADL"))
                .andExpect(jsonPath("$.cities[0].name").value("Adelaide"))
                .andExpect(jsonPath("$.cities[0].countryCode").value("AU"))
                .andExpect(jsonPath("$.cities[0].timeZone").value("Australia/Adelaide"))
                .andExpect(jsonPath("$.cities[19].cityId").value("VN-VTR"))
                .andExpect(jsonPath("$.cities[19].name").value("Viet Tri"));
    }

    /** A city that only one of the two knows is offered on the search page and then refused by the stub. */
    @Test
    void theStubKnowsTheSameCitiesAsTheDatabase() {
        assertThat(partner.cities()).containsExactlyInAnyOrderElementsOf(
                jdbc.sql("SELECT city_id, name, country_code, time_zone FROM city")
                        .query((row, n) -> new PartnerClient.City(row.getString("city_id"), row.getString("name"),
                                row.getString("country_code"), row.getString("time_zone")))
                        .list());
    }

    @Test
    void givesTheTimeZoneOfAKnownCity() {
        assertThat(search.timeZoneOf("AU-SYD")).isEqualTo(ZoneId.of("Australia/Sydney"));
    }

    @Test
    void givesTheCitiesOfATimeZone() {
        assertThat(search.citiesIn(ZoneId.of("Asia/Ho_Chi_Minh"))).containsExactly("VN-DLI", "VN-DAD",
                "VN-HLG", "VN-HAN", "VN-HCM", "VN-HOI", "VN-HUE", "VN-NHA", "VN-PQC", "VN-VTR");
        assertThat(search.citiesIn(ZoneId.of("Australia/Brisbane"))).containsExactly("AU-BNE", "AU-CNS", "AU-OOL");
        assertThat(search.citiesIn(ZoneId.of("Australia/Sydney"))).containsExactly("AU-CBR", "AU-SYD");
        assertThat(search.citiesIn(ZoneId.of("Australia/Melbourne"))).containsExactly("AU-MEL");
        assertThat(search.citiesIn(ZoneId.of("Europe/Paris"))).isEmpty();
    }

    @Test
    void anUnknownCityIsNotFound() {
        assertThatThrownBy(() -> search.timeZoneOf("XX-NONE"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
    }

    // Through every layer to the partner stub (#72), which holds the seed providers.

    @Test
    void searchAnswersWithThePartnerStubsProviders() throws Exception {
        mvc.perform(get("/search?cityId=AU-SYD&checkIn={in}&checkOut={out}", inTenDays(), inTenDays().plusDays(2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers.length()").value(2))
                .andExpect(jsonPath("$.providers[0].name").value("Bondi Coast Suites"))
                .andExpect(jsonPath("$.nextCursor").isEmpty());
    }

    @Test
    void providerRoomsAnswerWithThatProvidersRooms() throws Exception {
        mvc.perform(get("/providers/a0000000-0000-4000-8000-000000000004/rooms?cityId=AU-SYD&checkIn={in}&checkOut={out}",
                        inTenDays(), inTenDays().plusDays(2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rooms[0].roomId").value("b0000000-0000-4000-8000-000000000004"))
                .andExpect(jsonPath("$.rooms[0].premiumDiscount.packageId").value("c0000000-0000-4000-8000-000000000004"));
    }

    @Test
    void thePartnersErrorsReachTheCaller() throws Exception {
        // The partner refuses a check-in in the past with INVALID_REQUEST; CP answers with its own code for wrong input.
        mvc.perform(get("/search?cityId=AU-SYD&checkIn=2020-01-01&checkOut=2020-01-03"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(get("/providers/nobody/rooms?cityId=AU-SYD&checkIn={in}&checkOut={out}",
                        inTenDays(), inTenDays().plusDays(2)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private static LocalDate inTenDays() {
        return LocalDate.now().plusDays(10);
    }
}
