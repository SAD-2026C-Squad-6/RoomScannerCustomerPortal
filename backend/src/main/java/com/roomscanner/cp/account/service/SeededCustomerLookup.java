package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.api.AccountApi;
import com.roomscanner.cp.account.api.DevCustomerLookup;
import com.roomscanner.cp.account.repository.DevCustomerRepository;
import com.roomscanner.cp.shared.config.ConditionalOnDevCustomer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnDevCustomer
class SeededCustomerLookup implements DevCustomerLookup, AccountApi {

    // A1 in #32. Account and customer share this ID. No request value selects the user.
    private static final UUID A1 = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String EMAIL = "liv.parker@example.com";

    private final DevCustomerRepository customers;

    SeededCustomerLookup(DevCustomerRepository customers) {
        this.customers = customers;
    }

    @Override
    public Optional<UUID> activeCustomerId() {
        return customers.findActiveCustomer(A1, EMAIL);
    }

    @Override
    public Optional<String> emailOf(UUID customerId) {
        // A1's test address is available before seed loading. Only activeCustomerId verifies identity.
        return A1.equals(customerId) ? Optional.of(EMAIL) : Optional.empty();
    }
}
