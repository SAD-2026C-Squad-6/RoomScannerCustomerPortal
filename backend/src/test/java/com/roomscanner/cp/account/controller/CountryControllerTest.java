package com.roomscanner.cp.account.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.account.dto.CountryListResponse;
import com.roomscanner.cp.account.dto.CountryResponse;
import com.roomscanner.cp.account.service.CountryInternalApi;
import com.roomscanner.cp.shared.error.ApiException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Web-layer test: only the controller and the shared error handler, with the service mocked.
 * No database needed. Copy this shape for your own controllers.
 */
@WebMvcTest(CountryController.class)
class CountryControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CountryInternalApi countries;

    @Test
    void returnsTheContractShape() throws Exception {
        given(countries.listCountries()).willReturn(new CountryListResponse(List.of(
                new CountryResponse("TW", "Taiwan"), new CountryResponse("VN", "Vietnam"))));

        mvc.perform(get("/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countries.length()").value(2))
                .andExpect(jsonPath("$.countries[0].code").value("TW"))
                .andExpect(jsonPath("$.countries[0].name").value("Taiwan"));
    }

    @Test
    void apiExceptionBecomesTheSharedErrorBody() throws Exception {
        given(countries.listCountries())
                .willThrow(new ApiException(HttpStatus.CONFLICT, "SOME_RULE", "A rule was broken."));

        mvc.perform(get("/countries"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SOME_RULE"))
                .andExpect(jsonPath("$.message").value("A rule was broken."))
                .andExpect(jsonPath("$.details.length()").value(0));
    }

    @Test
    void unexpectedErrorIsA500WithoutInternals() throws Exception {
        given(countries.listCountries()).willThrow(new IllegalStateException("db password is wrong"));

        mvc.perform(get("/countries"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("Something went wrong. Please try again."));
    }

    @Test
    void wrongMethodUsesTheSharedErrorBody() throws Exception {
        mvc.perform(post("/countries"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void retryAfterIsSentWithTheSharedErrorBody() throws Exception {
        given(countries.listCountries()).willThrow(
                new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED", "Too many attempts.")
                        .retryAfter(Duration.ofMillis(89_500)));

        mvc.perform(get("/countries"))
                .andExpect(status().isLocked())
                .andExpect(header().string("Retry-After", "90"))
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }

    @Test
    void unknownPathUsesTheSharedErrorBody() throws Exception {
        mvc.perform(get("/no-such-endpoint"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
