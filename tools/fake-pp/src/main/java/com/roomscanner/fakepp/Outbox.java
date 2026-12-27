package com.roomscanner.fakepp;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Sends PP's own messages on Kafka and follows CP's acknowledgements (plan §4.1). An outcome CP hasn't acknowledged is
 * sent again with the same {@code messageId}: after 5 s, then 1 / 3 / 9 s, then every 60 s, for up to an hour. After
 * that it is FAILED and shown in {@code GET /fake/state}, where a tester can resend it by hand.
 */
@Component
class Outbox implements Publisher, DisposableBean {

    static final String CP_REQUESTS = "cp.requests";
    static final Duration GIVE_UP = Duration.ofHours(1);
    /** Seconds from one send to the next while CP stays silent: 5 s wait + 1 / 3 / 9 s, then every 60 s. */
    private static final long[] GAPS = {6, 8, 14};
    private static final long LATER_GAP = 60;
    private static final int JOURNAL_SIZE = 50;

    private static final Logger log = LoggerFactory.getLogger(Outbox.class);

    /** One outcome and what became of it. */
    static final class Sent {
        final String outcomeId;
        final String topic;
        final String key;
        final String operation;
        final String text;
        final Instant firstSent;
        final CountDownLatch acknowledged = new CountDownLatch(1);
        volatile int sends = 1;
        volatile Instant nextAt;
        volatile String state = "WAITING";   // WAITING, ACKNOWLEDGED, REFUSED, FAILED
        volatile Object answer;

        Sent(String outcomeId, String topic, String key, String operation, String text, Instant now) {
            this.outcomeId = outcomeId;
            this.topic = topic;
            this.key = key;
            this.operation = operation;
            this.text = text;
            this.firstSent = now;
            this.nextAt = now.plusSeconds(GAPS[0]);
        }
    }

    private final KafkaTemplate<String, String> kafka;
    private final Envelope envelope;
    private final Modes modes;
    private final Clock clock;
    private final Map<String, Sent> outcomes = new ConcurrentHashMap<>();
    private final Deque<String> journal = new ArrayDeque<>();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();

    @Autowired
    Outbox(KafkaTemplate<String, String> kafka, Envelope envelope, Modes modes) {
        this(kafka, envelope, modes, Clock.systemUTC());
    }

    Outbox(KafkaTemplate<String, String> kafka, Envelope envelope, Modes modes, Clock clock) {
        this.kafka = kafka;
        this.envelope = envelope;
        this.modes = modes;
        this.clock = clock;
        timer.scheduleWithFixedDelay(this::resendDue, 1, 1, TimeUnit.SECONDS);
    }

    @Override
    public void outcome(String topic, String cpOrderId, String operation, String outcomeId, Object data) {
        String text = envelope.request("fake-" + UUID.randomUUID(), outcomeId, operation, data);
        Sent sent = new Sent(outcomeId, topic, cpOrderId, operation, text, clock.instant());
        outcomes.put(outcomeId, sent);
        send(topic, cpOrderId, text);
        note("out " + operation + " " + outcomeId + " for order " + cpOrderId);
    }

    @Override
    public String ask(String key, String operation, Object data) {
        String correlationId = "fake-" + UUID.randomUUID();
        send(CP_REQUESTS, key == null ? correlationId : key, envelope.request("fake-" + UUID.randomUUID(), correlationId, operation, data));
        note("out " + operation + " " + correlationId);
        return correlationId;
    }

    @Override
    public boolean resend(String outcomeId) {
        Sent sent = outcomes.get(outcomeId);
        if (sent == null) {
            return false;
        }
        sent.sends++;
        send(sent.topic, sent.key, sent.text);
        note("out again " + sent.operation + " " + outcomeId + " (same messageId)");
        return true;
    }

    @Override
    public Optional<Ack> awaitAck(String outcomeId, Duration wait) throws InterruptedException {
        Sent sent = outcomes.get(outcomeId);
        if (sent == null || !sent.acknowledged.await(wait.toMillis(), TimeUnit.MILLISECONDS)) {
            return Optional.empty();
        }
        return Optional.of(new Ack("ACKNOWLEDGED".equals(sent.state), sent.answer));
    }

    /** CP's answer on cp.responses to one of our outcomes. False when it isn't one of ours. */
    boolean acknowledged(String correlationId, boolean ok, Object answer) {
        Sent sent = outcomes.get(correlationId);
        if (sent == null) {
            return false;
        }
        sent.answer = answer;
        sent.state = ok ? "ACKNOWLEDGED" : "REFUSED";
        sent.acknowledged.countDown();
        if (ok) {
            log.info("FAKE PP: CP acknowledged {} {}: {}", sent.operation, correlationId, answer);
            note("in acknowledgement of " + correlationId + ": " + answer);
        } else {
            // Not resent: CP answered, and the same message would be refused again. Shown in /fake/state.
            log.warn("FAKE PP: CP REFUSED {} {}: {}", sent.operation, correlationId, answer);
            note("in REFUSED " + correlationId + ": " + answer);
        }
        return true;
    }

    /** The outcomes CP hasn't acknowledged yet, or gave up on. */
    List<Map<String, Object>> unacknowledged() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Sent sent : outcomes.values()) {
            if ("WAITING".equals(sent.state) || "FAILED".equals(sent.state)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("outcomeId", sent.outcomeId);
                row.put("operation", sent.operation);
                row.put("cpOrderId", sent.key);
                row.put("state", sent.state);
                row.put("sends", sent.sends);
                list.add(row);
            }
        }
        return list;
    }

    /** The outcomes CP answered with {@code ok: false}, with its error (for example NOT_FOUND for an unknown order). */
    List<Map<String, Object>> refused() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Sent sent : outcomes.values()) {
            if ("REFUSED".equals(sent.state)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("outcomeId", sent.outcomeId);
                row.put("operation", sent.operation);
                row.put("cpOrderId", sent.key);
                row.put("state", sent.state);
                row.put("error", sent.answer);
                list.add(row);
            }
        }
        return list;
    }

    Optional<Sent> find(String outcomeId) {
        return Optional.ofNullable(outcomes.get(outcomeId));
    }

    synchronized void note(String line) {
        journal.addFirst(clock.instant() + " " + line);
        while (journal.size() > JOURNAL_SIZE) {
            journal.removeLast();
        }
    }

    synchronized List<String> journal() {
        return List.copyOf(journal);
    }

    void resendDue() {
        Instant now = clock.instant();
        for (Sent sent : outcomes.values()) {
            if (!"WAITING".equals(sent.state) || now.isBefore(sent.nextAt) || !modes.ackWait()) {
                continue;
            }
            if (now.isAfter(sent.firstSent.plus(GIVE_UP))) {
                sent.state = "FAILED";
                log.warn("FAKE PP: FAILED, CP never acknowledged {} {}", sent.operation, sent.outcomeId);
                continue;
            }
            sent.sends++;
            send(sent.topic, sent.key, sent.text);
            long gap = sent.sends <= GAPS.length ? GAPS[sent.sends - 1] : LATER_GAP;
            sent.nextAt = now.plusSeconds(gap);
            log.info("FAKE PP: no acknowledgement of {} yet, sent again ({} sends)", sent.outcomeId, sent.sends);
        }
    }

    private void send(String topic, String key, String text) {
        kafka.send(topic, key, text).whenComplete((done, failure) -> {
            if (failure != null) {
                log.warn("FAKE PP: a message on {} could not be sent: {}", topic, failure.getMessage());
            }
        });
    }

    @Override
    public void destroy() {
        timer.shutdownNow();
    }
}
