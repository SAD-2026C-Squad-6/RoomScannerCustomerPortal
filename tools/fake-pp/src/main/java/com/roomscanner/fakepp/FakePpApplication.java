package com.roomscanner.fakepp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.ObjectMapper;

/**
 * A fake Team 11 Provider Portal (#118, plan {@code docs/infra/39-fake-pp-responder-plan.md}). It answers CP on a
 * local Kafka broker with fixed data, so each of us can run the whole CP side alone. It proves nothing about the
 * real integration with Team 11.
 */
@SpringBootApplication
public class FakePpApplication {

    private static final Logger log = LoggerFactory.getLogger(FakePpApplication.class);

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(FakePpApplication.class);
        app.addListeners(new LocalBrokerCheck());
        app.run(args);
        log.info("FAKE PP is running. This is not Team 11's Provider Portal.");
    }

    @Bean
    Fixtures fixtures(ObjectMapper json) {
        return Fixtures.load(json);
    }
}
