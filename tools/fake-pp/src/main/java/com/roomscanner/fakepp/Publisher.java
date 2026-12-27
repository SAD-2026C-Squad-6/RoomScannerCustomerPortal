package com.roomscanner.fakepp;

import java.time.Duration;
import java.util.Optional;

/** Sends the messages PP starts itself (#119). {@link Outbox} is the Kafka one; the unit tests keep a list. */
interface Publisher {

    /**
     * An outcome on {@code booking.outcome} or {@code payout.status}, keyed by the order (7e). Its {@code correlationId}
     * is the {@code outcomeId}. It is sent again until CP acknowledges it on {@code cp.responses}.
     */
    void outcome(String topic, String cpOrderId, String operation, String outcomeId, Object data);

    /** A request to CP on {@code cp.requests} ({@code rating.stats.get}); a null key means its correlationId. Returns
     * the correlationId. */
    String ask(String key, String operation, Object data);

    /** Sends a sent outcome again, with the same {@code messageId}. False when there is no such outcome. */
    boolean resend(String outcomeId);

    /** Waits for CP's acknowledgement of an outcome: its data, or empty after the wait. */
    Optional<Object> awaitAck(String outcomeId, Duration wait) throws InterruptedException;
}
