package com.roomscanner.cp.search.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.roomscanner.cp.search.repository.CityRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** The partner calls: answers pass through unchanged, and each kind of partner failure becomes the contract's code. */
class SearchServiceTest {

    private static final SearchQuery QUERY = new SearchQuery("VN-HCM", null, List.of(), List.of(), List.of(),
            LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 18), null, 20);

    private final PartnerClient partner = mock(PartnerClient.class);
    // 100 ms instead of 5 s, so the "too slow" test is quick.
    private final SearchService search = new SearchService(mock(CityRepository.class), partner, Duration.ofMillis(100));

    @Test
    void thePartnersAnswerComesBackUnchanged() {
        SearchResult answer = new SearchResult(List.of(), "20");
        when(partner.search(QUERY)).thenReturn(answer);

        assertThat(search.search(QUERY)).isSameAs(answer);
    }

    @Test
    void providerRoomsAskThePartnerForThatProvider() {
        RoomList answer = new RoomList(List.of(), null);
        when(partner.providerRooms("prov-1", QUERY)).thenReturn(answer);

        assertThat(search.providerRooms("prov-1", QUERY)).isSameAs(answer);
    }

    @Test
    void aSlowPartnerIsATimeout() {
        when(partner.search(any())).thenAnswer(call -> {
            Thread.sleep(2_000);
            return new SearchResult(List.of(), null);
        });

        assertThatThrownBy(() -> search.search(QUERY)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
            assertThat(e.code()).isEqualTo("PARTNER_TIMEOUT");
        });
    }

    @Test
    void thePartnerRefusingOurCredentialsIsUnavailable() {
        when(partner.search(any())).thenThrow(new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Bad key."));

        assertUnavailable();
    }

    @Test
    void aPartnerServerErrorIsUnavailable() {
        when(partner.search(any())).thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DOWN", "Down."));

        assertUnavailable();
    }

    @Test
    void anUnexpectedPartnerFailureIsUnavailable() {
        when(partner.search(any())).thenThrow(new IllegalStateException("connection reset"));

        assertUnavailable();
    }

    @Test
    void thePartnersBadRequestPassesThrough() {
        ApiException invalid = new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "checkIn can't be in the past.");
        when(partner.search(any())).thenThrow(invalid);

        assertThatThrownBy(() -> search.search(QUERY)).isSameAs(invalid);
    }

    @Test
    void thePartnersNotFoundPassesThrough() {
        ApiException notFound = new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Unknown provider.");
        when(partner.providerRooms(any(), any())).thenThrow(notFound);

        assertThatThrownBy(() -> search.providerRooms("nobody", QUERY)).isSameAs(notFound);
    }

    private void assertUnavailable() {
        assertThatThrownBy(() -> search.search(QUERY)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
            assertThat(e.code()).isEqualTo("PARTNER_UNAVAILABLE");
        });
    }
}
