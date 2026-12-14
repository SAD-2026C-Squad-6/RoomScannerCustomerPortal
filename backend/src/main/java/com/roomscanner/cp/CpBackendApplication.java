package com.roomscanner.cp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Customer Portal backend: one Spring Boot application (modular monolith).
 *
 * <p>
 * One top-level package per module from the BE container diagram (M1):
 * {@code account}, {@code search}, {@code bookingpayment}, {@code premium},
 * {@code eventnotification} (Events &amp; notifications), {@code review}, plus {@code shared}.
 * Inside each: {@code api} (the only part other modules may import), {@code controller} (REST),
 * {@code service} (internal API interfaces + the services that implement them),
 * {@code repository} (data access and JPA entities), {@code dto} (what goes in and out of the API).
 * {@code account} has the worked example.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CpBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(CpBackendApplication.class, args);
    }
}
