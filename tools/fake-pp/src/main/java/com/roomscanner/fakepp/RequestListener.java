package com.roomscanner.fakepp;

import com.roomscanner.fakepp.Requests.Handled;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Reads CP's requests on {@code pp.requests} and sends the replies on {@code pp.responses}. A reply has the request's
 * own key (the {@code cpOrderId} for a booking, contract 7c), else its {@code correlationId}. The reply modes of
 * plan §6 are applied here; the work itself is {@link Requests}.
 */
@Component
class RequestListener implements DisposableBean {

    static final String REQUESTS = "pp.requests";
    static final String RESPONSES = "pp.responses";
    static final Duration SLOW = Duration.ofSeconds(7);

    private static final Logger log = LoggerFactory.getLogger(RequestListener.class);

    private final Requests requests;
    private final Modes modes;
    private final KafkaTemplate<String, String> kafka;
    // The first copies that drop-first ignored, so their resend is answered.
    private final Set<String> dropped = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService later = Executors.newSingleThreadScheduledExecutor();

    RequestListener(Requests requests, Modes modes, KafkaTemplate<String, String> kafka) {
        this.requests = requests;
        this.modes = modes;
        this.kafka = kafka;
    }

    @KafkaListener(topics = REQUESTS)
    void onRequest(ConsumerRecord<String, String> record) {
        String text = record.value();
        Modes.Reply mode = modes.reply();
        if (mode == Modes.Reply.SILENT) {
            log.info("FAKE PP: silent mode, a request is left unanswered");
            return;
        }
        Handled handled;
        try {
            if (mode == Modes.Reply.DROP_FIRST && dropFirst(text)) {
                return;
            }
            handled = requests.handle(text);
        } catch (IllegalArgumentException e) {
            // Not a request from CP, so there is nobody to answer. The text isn't logged: it can hold customer data.
            log.warn("FAKE PP: ignored a message on {}: {}", REQUESTS, e.getMessage());
            return;
        }
        log.info("FAKE PP: {} {} (messageId {}, {})", handled.request().operation(),
                handled.reply().isPresent() ? "answered" : "not answered", handled.request().messageId(),
                handled.repeat() ? "a repeat, saved reply" : "new");
        if (handled.reply().isEmpty()) {
            return;
        }
        if (mode == Modes.Reply.LOSE_FIRST_REPLY && !handled.repeat()) {
            log.info("FAKE PP: lose-first-reply mode, the reply was saved but not sent");
            return;
        }
        String key = handled.key() != null ? handled.key()
                : record.key() != null ? record.key() : handled.request().correlationId();
        String topic = handled.topic();
        String reply = handled.reply().get();
        int copies = modes.replyTwice() ? 2 : 1;
        for (int i = 0; i < copies; i++) {
            if (mode == Modes.Reply.SLOW) {
                later.schedule(() -> send(topic, key, reply), SLOW.toMillis(), TimeUnit.MILLISECONDS);
            } else {
                send(topic, key, reply);
            }
        }
    }

    /** True for the first copy of a messageId, which drop-first ignores. */
    private boolean dropFirst(String text) {
        String messageId = requests.messageIdOf(text);
        if (requests.answered(messageId) || !dropped.add(messageId)) {
            return false;
        }
        log.info("FAKE PP: drop-first mode, the first copy of {} is ignored", messageId);
        return true;
    }

    private void send(String topic, String key, String reply) {
        kafka.send(topic, key, reply).whenComplete((sent, failure) -> {
            if (failure != null) {
                log.warn("FAKE PP: a reply could not be sent: {}", failure.getMessage());
            }
        });
    }

    @Override
    public void destroy() {
        later.shutdownNow();
    }
}
