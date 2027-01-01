package com.roomscanner.cp.search.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.search.repository.CityRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.City;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Our city table after PP's list was fetched, on a real PostgreSQL: it decides which rows are allowed. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class CityListFetchTest {

    private static final City CAN_THO = new City("VN-VCA", "Can Tho", "VN", "Asia/Ho_Chi_Minh");

    @Autowired CityRepository cities;
    @Autowired JdbcClient jdbc;
    @Autowired ObjectProvider<CityListFetch> atStart;

    private final PartnerClient pp = mock(PartnerClient.class);
    private List<City> before;
    private CityListFetch fetch;

    @BeforeEach
    void ours() {
        before = table();
        fetch = new CityListFetch(pp, cities, Duration.ZERO, Duration.ofMillis(10));
    }

    @AfterEach
    void putBack() {
        fetch.stop();
        jdbc.sql("DELETE FROM city WHERE city_id NOT IN (:ids)")
                .param("ids", before.stream().map(City::cityId).toList()).update();
        before.forEach(city -> jdbc.sql("UPDATE city SET name = ?, time_zone = ? WHERE city_id = ?")
                .params(city.name(), city.timeZone(), city.cityId()).update());
    }

    @Test
    void theSameListChangesNothing(CapturedOutput log) {
        fetchOnce(before);

        assertThat(table()).isEqualTo(before);
        assertThat(log).contains("PP's city list: 20 cities, 0 added, 0 changed, 0 skipped");
    }

    @Test
    void aNewCityIsAdded(CapturedOutput log) {
        fetchOnce(with(before, CAN_THO));

        assertThat(table()).hasSize(21).contains(CAN_THO);
        assertThat(log).contains("PP's city list: 21 cities, 1 added, 0 changed, 0 skipped");
    }

    /** PP owns the list, and a quote's time zone is compared with ours (RoomNames), so theirs counts. */
    @Test
    void anotherNameOrTimeZoneIsTakenOver(CapturedOutput log) {
        fetchOnce(replaced(replaced(before, new City("VN-DAD", "Đà Nẵng", "VN", "Asia/Ho_Chi_Minh")),
                new City("AU-CBR", "Canberra", "AU", "Australia/Canberra")));

        assertThat(table()).hasSize(20).contains(new City("VN-DAD", "Đà Nẵng", "VN", "Asia/Ho_Chi_Minh"),
                new City("AU-CBR", "Canberra", "AU", "Australia/Canberra"));
        assertThat(log).contains("0 added, 2 changed, 0 skipped")
                .contains("AU-CBR").contains("Australia/Sydney").contains("Australia/Canberra");
    }

    /** Events point at cities, so a row never goes away. */
    @Test
    void aCityThatPpNoLongerListsStaysAndIsReported(CapturedOutput log) {
        fetchOnce(before.stream().filter(city -> !city.cityId().equals("AU-DRW")).toList());

        assertThat(table()).isEqualTo(before);
        assertThat(log).contains("no longer lists").contains("[AU-DRW]");
    }

    @Test
    void aRowThatCannotBeRightIsSkippedAndTheRestStillCounts(CapturedOutput log) {
        fetchOnce(with(before,
                new City("ZZ-ONE", "No such country", "ZZ", "Asia/Ho_Chi_Minh"),
                new City("VN-TWO", "No such time zone", "VN", "Asia/Can_Tho"),
                new City("VN-THR", "The ID says another country", "AU", "Asia/Ho_Chi_Minh"),
                CAN_THO));

        assertThat(table()).hasSize(21).contains(CAN_THO);
        assertThat(log).contains("1 added, 0 changed, 3 skipped")
                .contains("ZZ-ONE").contains("VN-TWO").contains("VN-THR");
    }

    @Test
    void aKnownCityWithATimeZoneThatDoesNotExistKeepsOurs(CapturedOutput log) {
        fetchOnce(replaced(before, new City("VN-HUE", "Hue", "VN", "Vietnam")));

        assertThat(table()).isEqualTo(before);
        assertThat(log).contains("0 added, 0 changed, 1 skipped").doesNotContain("no longer lists");
    }

    /** PostgreSQL can't save a zero character. Asking PP again would bring the same list. */
    @Test
    void aChangeThatTheDatabaseRefusesIsSkippedAndTheRestStillCounts(CapturedOutput log) {
        fetchOnce(with(replaced(before, new City("VN-DAD", "Da\0Nang", "VN", "Asia/Ho_Chi_Minh")),
                new City("VN-VCA", "Can\0Tho", "VN", "Asia/Ho_Chi_Minh"),
                new City("VN-VII", "Vinh", "VN", "Asia/Ho_Chi_Minh")));

        assertThat(table()).hasSize(21).containsAll(before)
                .contains(new City("VN-VII", "Vinh", "VN", "Asia/Ho_Chi_Minh"));
        assertThat(log).contains("1 added, 0 changed, 2 skipped").doesNotContain("we don't know its country");
    }

    @Test
    void aCityThatIsListedTwiceCountsOnce(CapturedOutput log) {
        fetchOnce(with(before, CAN_THO, new City("VN-VCA", "Can Tho again", "VN", "Asia/Ho_Chi_Minh"),
                new City("VN-DAD", "Da Nang again", "VN", "Asia/Ho_Chi_Minh")));

        assertThat(table()).hasSize(21).containsAll(before).contains(CAN_THO);
        assertThat(log).contains("1 added, 0 changed, 2 skipped").contains("VN-DAD").doesNotContain("no longer lists");
    }

    @Test
    void noAnswerIsTriedAgain() {
        when(pp.cities()).thenThrow(noAnswer()).thenThrow(noAnswer()).thenReturn(with(before, CAN_THO));

        fetch.start();

        await().atMost(Duration.ofSeconds(10)).until(() -> !fetch.isRunning());
        verify(pp, times(3)).cities();
        assertThat(table()).contains(CAN_THO);
    }

    @Test
    void itStopsAskingAfterFiveTriesAndOurCopyStays(CapturedOutput log) {
        when(pp.cities()).thenThrow(noAnswer());

        fetch.start();

        await().atMost(Duration.ofSeconds(10)).until(() -> !fetch.isRunning());
        verify(pp, times(5)).cities();
        assertThat(table()).isEqualTo(before);
        assertThat(log).contains("try 5 of 5");
    }

    /** Right after a start Kafka hasn't given us our place in the group yet, so PP's answer would come too late. */
    @Test
    void itWaitsBeforeTheFirstTry() throws Exception {
        fetch = new CityListFetch(pp, cities, Duration.ofHours(1), Duration.ZERO);

        fetch.start();

        Thread.sleep(500);
        assertThat(fetch.isRunning()).isTrue();
        verify(pp, never()).cities();
    }

    @Test
    void theBackendCanStopWhileItWaitsForTheNextTry() {
        when(pp.cities()).thenThrow(noAnswer());
        fetch = new CityListFetch(pp, cities, Duration.ZERO, Duration.ofHours(1));
        fetch.start();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> verify(pp).cities());

        fetch.stop();

        await().atMost(Duration.ofSeconds(5)).until(() -> !fetch.isRunning());
        verify(pp, times(1)).cities();
    }

    /** The stub's list is our own, so there is nothing to fetch. */
    @Test
    void withTheStubNothingIsFetchedAtTheStart() {
        assertThat(atStart.getIfAvailable()).isNull();
    }

    private void fetchOnce(List<City> theirs) {
        when(pp.cities()).thenReturn(theirs);
        fetch.start();
        await().atMost(Duration.ofSeconds(10)).until(() -> !fetch.isRunning());
        verify(pp, times(1)).cities();
    }

    private List<City> table() {
        return jdbc.sql("SELECT city_id, name, country_code, time_zone FROM city ORDER BY city_id")
                .query(City.class).list();
    }

    private static List<City> with(List<City> list, City... more) {
        List<City> all = new ArrayList<>(list);
        all.addAll(List.of(more));
        return all;
    }

    private static List<City> replaced(List<City> list, City city) {
        return list.stream().map(one -> one.cityId().equals(city.cityId()) ? city : one).toList();
    }

    private static ApiException noAnswer() {
        return new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT",
                "The accommodation partner did not answer in time. Please try again.");
    }
}
