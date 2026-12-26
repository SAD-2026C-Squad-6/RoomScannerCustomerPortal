package com.roomscanner.cp.shared.email;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Stand-in for {@link EmailSender} until the Mailtrap sender (#88) replaces it. It sends nothing and logs only which
 * email it was, never the address or the data.
 */
@Component
class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public boolean simulated() { return true; }

    @Override
    public void send(String to, EmailTemplate template, Map<String, String> data) {
        log.info("Email stub: {} not sent", template);
    }
}
