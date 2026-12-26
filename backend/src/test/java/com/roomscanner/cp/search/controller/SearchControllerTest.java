package com.roomscanner.cp.search.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.search.service.SearchInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient.ProviderSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomSummary;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer only: the query parameters reach the service as the partner's query, and its answer comes back as JSON. */
@WebMvcTest(SearchController.class)
class SearchControllerTest {

    private static final String STAY = "cityId=VN-HCM&checkIn=2027-01-15&checkOut=2027-01-18";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    SearchInternalApi search;

    @Test
    void theFrontendsParametersBecomeThePartnersQuery() throws Exception {
        given(search.search(any())).willReturn(new SearchResult(List.of(), null));

        // The same shape as frontend/src/modules/search/services/searchService.js sends: lists comma-joined.
        mvc.perform(get("/search?" + STAY + "&keyword={keyword}&providerTypes=HOMESTAY,HOTEL"
                        + "&roomTypes=SINGLE_TWIN&amenities=FREE_WIFI,KITCHEN&cursor=20&pageSize=20", "single bed"))
                .andExpect(status().isOk());

        verify(search).search(new SearchQuery("VN-HCM", "single bed", List.of("HOMESTAY", "HOTEL"),
                List.of("SINGLE_TWIN"), List.of("FREE_WIFI", "KITCHEN"), LocalDate.of(2027, 1, 15),
                LocalDate.of(2027, 1, 18), "20", 20));
    }

    @Test
    void missingFiltersBecomeEmptyListsAndPageSize20() throws Exception {
        given(search.search(any())).willReturn(new SearchResult(List.of(), null));

        mvc.perform(get("/search?" + STAY)).andExpect(status().isOk());

        verify(search).search(new SearchQuery("VN-HCM", null, List.of(), List.of(), List.of(),
                LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 18), null, 20));
    }

    @Test
    void emptyListValuesBecomeEmptyLists() throws Exception {
        given(search.search(any())).willReturn(new SearchResult(List.of(), null));

        mvc.perform(get("/search?" + STAY + "&amenities=&providerTypes=,&roomTypes=")).andExpect(status().isOk());

        verify(search).search(new SearchQuery("VN-HCM", null, List.of(), List.of(), List.of(),
                LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 18), null, 20));
    }

    @Test
    void thePartnersAnswerIsSentAsItIs() throws Exception {
        given(search.search(any())).willReturn(new SearchResult(List.of(new ProviderSummary("prov-1",
                "Saigon River Boutique", "https://cdn.example/logo.png", "HOTEL", null, List.of("FREE_WIFI"),
                List.of("DOUBLE"), List.of(new RoomSummary("room-1", "DOUBLE", 3,
                        new Money(1_800_000, "VND"))))), "20"));

        mvc.perform(get("/search?" + STAY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers[0].providerId").value("prov-1"))
                .andExpect(jsonPath("$.providers[0].roomSummaries[0].quantityAvailable").value(3))
                .andExpect(jsonPath("$.providers[0].roomSummaries[0].pricePerNight.currency").value("VND"))
                .andExpect(jsonPath("$.nextCursor").value("20"));
    }

    @Test
    void providerRoomsUseThePathIdAndTheSameParameters() throws Exception {
        given(search.providerRooms(any(), any())).willReturn(new RoomList(List.of(), null));

        mvc.perform(get("/providers/prov-1/rooms?" + STAY + "&amenities=FREE_WIFI"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rooms.length()").value(0));

        verify(search).providerRooms(eq("prov-1"), eq(new SearchQuery("VN-HCM", null, List.of(), List.of(),
                List.of("FREE_WIFI"), LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 18), null, 20)));
    }

    @Test
    void providerRoomsPassOnEveryParameter() throws Exception {
        given(search.providerRooms(any(), any())).willReturn(new RoomList(List.of(), null));

        mvc.perform(get("/providers/prov-1/rooms?" + STAY + "&keyword=pets&providerTypes=HOTEL&roomTypes=DOUBLE,BUNK"
                        + "&amenities=FREE_WIFI&cursor=20&pageSize=20"))
                .andExpect(status().isOk());

        verify(search).providerRooms(eq("prov-1"), eq(new SearchQuery("VN-HCM", "pets", List.of("HOTEL"),
                List.of("DOUBLE", "BUNK"), List.of("FREE_WIFI"), LocalDate.of(2027, 1, 15),
                LocalDate.of(2027, 1, 18), "20", 20)));
    }

    @Test
    void providerRoomsCheckTheParametersLikeSearch() throws Exception {
        mvc.perform(get("/providers/prov-1/rooms?checkIn=2027-01-15&checkOut=2027-01-18"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("cityId"));
        mvc.perform(get("/providers/prov-1/rooms?" + STAY + "&pageSize=10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("pageSize"));
        verifyNoInteractions(search);
    }

    @Test
    void aMissingCityIsAValidationError() throws Exception {
        mvc.perform(get("/search?checkIn=2027-01-15&checkOut=2027-01-18"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("cityId"));
        verifyNoInteractions(search);
    }

    @Test
    void aWrongDateIsAValidationError() throws Exception {
        mvc.perform(get("/search?cityId=VN-HCM&checkIn=15/01/2027&checkOut=2027-01-18"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(search);
    }

    @Test
    void aPageSizeOtherThan20IsAValidationError() throws Exception {
        mvc.perform(get("/search?" + STAY + "&pageSize=500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("pageSize"));
        mvc.perform(get("/search?" + STAY + "&pageSize=10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("pageSize"));
        verifyNoInteractions(search);
    }

    @Test
    void aPartnerTimeoutIsSentInTheSharedErrorShape() throws Exception {
        given(search.search(any())).willThrow(new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT",
                "The accommodation partner did not answer in time. Please try again."));

        mvc.perform(get("/search?" + STAY))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("PARTNER_TIMEOUT"));
    }
}
