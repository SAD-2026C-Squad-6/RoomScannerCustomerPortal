package com.roomscanner.cp.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.TransactionSystemException;

class RefreshFailureTest {
    @Test
    void unknownCommitIsNotAdvertisedAsSafeToRetry() {
        var request = new MockHttpServletRequest("POST", "/auth/refresh");
        var advice = new ApiExceptionHandler();
        assertThat(advice.unavailable(new TransactionSystemException("commit"), request).getBody().code())
                .isEqualTo("REFRESH_OUTCOME_UNKNOWN");
        assertThat(advice.unavailable(new DataAccessResourceFailureException("lookup"), request).getBody().code())
                .isEqualTo("AUTH_DEPENDENCY_UNAVAILABLE");
    }
}
