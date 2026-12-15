package com.roomscanner.cp.shared.security;

import com.roomscanner.cp.account.api.DevCustomerLookup;
import com.roomscanner.cp.shared.config.ConditionalOnDevCustomer;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnDevCustomer
class DevCustomerConfiguration {

    @Bean
    DevCustomerFilter devCustomerFilter(DevCustomerLookup customers, ObjectMapper mapper) {
        LoggerFactory.getLogger(DevCustomerConfiguration.class)
                .warn("Dev customer A1 enabled for loopback. Disable before testing real login.");
        return new DevCustomerFilter(customers, mapper);
    }
}
