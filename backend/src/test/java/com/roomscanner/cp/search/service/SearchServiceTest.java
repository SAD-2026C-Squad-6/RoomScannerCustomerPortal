package com.roomscanner.cp.search.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.roomscanner.cp.search.repository.CityRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** The partner calls: answers pass through unchanged, and each kind of partner failure becomes the contract's code. */
class SearchServiceTest {

    private static final SearchQuery QUERY = new SearchQuery("VN-HCM", null, List.of(), List.of(), List.of(),
            LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 18), null, 20);

    private final PartnerClient partner = mock(PartnerClient.class);
    private final SearchService search = new SearchService(mock(CityRepository.class), partner);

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

    /** The 5 s wait itself is in the Kafka client. Its 504 must reach the customer, not turn into a 502. */
    @Test
    void aPartnerThatDidNotAnswerInTimeStaysATimeout() {
        ApiException tooSlow = new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT", "Too slow.");
        when(partner.search(any())).thenThrow(tooSlow);

        assertThatThrownBy(() -> search.search(QUERY)).isSameAs(tooSlow);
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
    void thePartnersInvalidRequestBecomesValidationFailedWithItsDetails() {
        List<FieldIssue> details = List.of(new FieldIssue("checkIn", "in_the_past"));
        when(partner.search(any())).thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                "checkIn can't be in the past.", details));

        assertThatThrownBy(() -> search.search(QUERY)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.code()).isEqualTo("VALIDATION_FAILED");
            assertThat(e.getMessage()).isEqualTo("checkIn can't be in the past.");
            assertThat(e.details()).isEqualTo(details);
        });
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
