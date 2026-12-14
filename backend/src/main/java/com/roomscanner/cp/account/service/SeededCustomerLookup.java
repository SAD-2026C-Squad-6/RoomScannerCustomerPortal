package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.api.DevCustomerLookup;
import com.roomscanner.cp.account.repository.DevCustomerRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("dev")
class SeededCustomerLookup implements DevCustomerLookup {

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
}
