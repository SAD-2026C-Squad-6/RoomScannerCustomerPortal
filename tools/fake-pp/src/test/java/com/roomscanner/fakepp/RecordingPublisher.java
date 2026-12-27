package com.roomscanner.fakepp;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/** Keeps what would go to Kafka, and answers every outcome at once (recorded, unless a test sets {@link #ack}). */
class RecordingPublisher implements Publisher {

    record Message(String topic, String key, String operation, String id, Object data) {
    }

    final List<Message> sent = new CopyOnWriteArrayList<>();
    /** What CP answers every outcome; a test can change it. */
    volatile Ack ack = new Ack(true, TestData.JSON.readTree("{\"recorded\":true,\"duplicate\":false}"));

    @Override
    public void outcome(String topic, String cpOrderId, String operation, String outcomeId, Object data) {
        sent.add(new Message(topic, cpOrderId, operation, outcomeId, data));
    }

    @Override
    public String ask(String key, String operation, Object data) {
        String correlationId = "corr-" + sent.size();
        sent.add(new Message(Outbox.CP_REQUESTS, key == null ? correlationId : key, operation, correlationId, data));
        return correlationId;
    }

    @Override
    public boolean resend(String outcomeId) {
        return sent.stream().anyMatch(m -> m.id().equals(outcomeId));
    }

    @Override
    public Optional<Ack> awaitAck(String outcomeId, Duration wait) {
        return Optional.ofNullable(ack);
    }

    /** Waits for the background timers until {@code count} messages were sent. */
    List<Message> await(int count) throws InterruptedException {
        long until = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (sent.size() < count && System.nanoTime() < until) {
            Thread.sleep(20);
        }
        return List.copyOf(sent);
    }
}
