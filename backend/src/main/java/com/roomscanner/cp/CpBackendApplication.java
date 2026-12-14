package com.roomscanner.cp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Customer Portal backend: one Spring Boot application (modular monolith).
 *
 * <p>
 * One top-level package per module from the BE container diagram:
 * {@code account}, {@code search},
 * {@code bookingpayment}, {@code premiumevents}, {@code notification},
 * {@code review}, plus {@code shared}.
 * Inside each: {@code controller} (REST), {@code service} (rules),
 * {@code repository} (data access and
 * JPA entities), {@code dto} (what goes in and out of the API). {@code account}
 * has the worked example.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CpBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(CpBackendApplication.class, args);
    }
}
