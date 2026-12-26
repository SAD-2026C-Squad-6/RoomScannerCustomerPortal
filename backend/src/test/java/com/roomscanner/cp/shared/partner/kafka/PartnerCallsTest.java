package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import tools.jackson.databind.json.JsonMapper;

/** What {@link KafkaPartnerClientTest} can't show with a working database. */
class PartnerCallsTest {

    /** Our database is broken, not Team 11: the customer must not read that the partner isn't available. */
    @Test
    void aFailedSaveStaysOurOwnError() {
        SavedRequests requests = mock(SavedRequests.class);
        PartnerSender sender = mock(PartnerSender.class);
        when(requests.save(any(), any(), any(), any(), any())).thenThrow(new DataAccessResourceFailureException("down"));
        PartnerCalls calls = new PartnerCalls(requests, new PartnerMessages(JsonMapper.shared()), sender,
                mock(BookingMessages.class));

        assertThatThrownBy(() -> calls.ask("catalogue.cities.list", "CATALOGUE", null, Map.of()))
                .isInstanceOf(DataAccessResourceFailureException.class);
        verifyNoInteractions(sender);
    }
}
