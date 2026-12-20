package com.roomscanner.cp.bookingpayment.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.bookingpayment.api.BookingPaymentApi;
import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class DevPaymentStubProfileTest {

    @Autowired
    BookingPaymentApi payments;

    @Autowired
    TransactionTemplate transaction;

    @Test
    void theAppStartsWithTheStubAndItRefusesToRunInsideATransaction() {
        PaySubscriptionRequest request =
                new PaySubscriptionRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> payments.paySubscription(request)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}
