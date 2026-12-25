package com.roomscanner.cp.shared.controller;

import com.roomscanner.cp.eventnotification.api.*;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.security.AccessTokens.Verified;
import com.roomscanner.cp.shared.security.SessionEnded;
import com.roomscanner.cp.shared.security.SocketAuthorization;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import org.springframework.web.socket.adapter.NativeWebSocketSession;
import tools.jackson.databind.ObjectMapper;

/**
 * One process. Guard maps, phase changes, timers and queue accounting with the same short lock.
 * Run blocking calls outside it. Each connection object is one generation, never reused.
 */
@Component
@Primary
@Profile("live-notifications")
public class NotificationSocket extends AbstractWebSocketHandler implements NotificationPusher {
    private static final CloseStatus INVALID = new CloseStatus(4401);
    private static final CloseStatus FORBIDDEN = new CloseStatus(4403);
    private static final CloseStatus TIMEOUT = new CloseStatus(4408);
    // A suspended tab can miss a heartbeat. The client should reconnect with backoff, not stop on 1008.
    private static final CloseStatus MISSED_PONG = new CloseStatus(4410);
    private static final TextMessage PING = new TextMessage("{\"type\":\"ping\"}");
    private final Map<String, Client> sockets = new HashMap<>();
    private final Map<UUID, Set<Client>> customers = new HashMap<>();
    private final Map<String,Integer> waiting = new HashMap<>();
    private final ScheduledThreadPoolExecutor timers = new ScheduledThreadPoolExecutor(2);
    private final ExecutorService io = Executors.newVirtualThreadPerTaskExecutor();
    private final SocketAuthorization auth;
    private final ObjectProvider<NotificationPushEligibility> eligibility;
    private final Clock clock;
    private final SocketFrames frames;
    private final long heartbeatMs;
    private final long pongMs;
    private final int capacity;
    private final long deliveryMs;
    private int occupied;
    private boolean stopping;

    public NotificationSocket(SocketAuthorization auth, ObjectProvider<NotificationPushEligibility> eligibility,
                              ObjectMapper json, Clock clock,
                              @Value("${cp.socket.heartbeat-ms:30000}") long heartbeatMs,
                              @Value("${cp.socket.pong-ms:60000}") long pongMs,
                              @Value("${cp.socket.delivery-ms:10000}") long deliveryMs,
                              @Value("${cp.socket.capacity:1000}") int capacity) {
        this.auth = auth;
        this.eligibility = eligibility;
        this.frames = new SocketFrames(json);
        this.clock = clock;
        this.heartbeatMs = heartbeatMs;
        this.pongMs = pongMs;
        this.capacity = capacity;
        this.deliveryMs = deliveryMs;
        if (capacity < 1 || deliveryMs < 100) throw new IllegalArgumentException("Invalid socket limit");
        if (heartbeatMs < 100 || pongMs < heartbeatMs) throw new IllegalArgumentException("Invalid heartbeat interval");
        timers.setRemoveOnCancelPolicy(true);
    }

    private enum Phase { WAITING, AUTHENTICATING, ACTIVE, CLOSED }
    private record Frame(TextMessage message, UUID eventNotice) {}

    private static final class Client {
        final WebSocketSession socket;
        final String ip;
        final Deque<Frame> queue = new ArrayDeque<>();
        Phase phase = Phase.WAITING;
        Verified access;
        ScheduledFuture<?> deadline;
        ScheduledFuture<?> heartbeat;
        ScheduledFuture<?> pong;
        boolean writing;
        boolean pingQueued;
        long pingNumber;
        long operation;
        ScheduledFuture<?> watchdog;
        int bytes;
        int work;

        Client(WebSocketSession socket, String ip) {
            this.socket = socket;
            this.ip = ip;
        }
    }

    public synchronized boolean hasCapacity(String ip) {
        return !stopping && occupied < capacity && waiting.getOrDefault(ip,0) < 20;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession socket) throws IOException {
        String ip = (String) socket.getAttributes().get("source");
        // Spring's StandardWebSocketSession uses BasicRemote, so the async timeout alone is insufficient.
        if (socket instanceof NativeWebSocketSession nativeSocket) {
            var session = nativeSocket.getNativeSession(jakarta.websocket.Session.class);
            if (session != null) session.getUserProperties()
                    .put("org.apache.tomcat.websocket.BLOCKING_SEND_TIMEOUT",deliveryMs);
        }
        socket.setTextMessageSizeLimit(16384);
        socket.setBinaryMessageSizeLimit(16384);
        synchronized (this) {
            if (ip != null && hasCapacity(ip)) {
                var client = new Client(socket,ip);
                sockets.put(socket.getId(),client);
                occupied++;
                waiting.merge(ip,1,Integer::sum);
                client.deadline = later(() -> timeout(client),5000);
                return;
            }
        }
        socket.close(CloseStatus.SERVER_ERROR); // capacity changed during Upgrade, client can retry
    }

    private ScheduledFuture<?> later(Runnable action, long millis) {
        return timers.schedule(action,millis,TimeUnit.MILLISECONDS);
    }

    private synchronized void timeout(Client c) {
        if (c.phase != Phase.ACTIVE) close(c,TIMEOUT);
    }

    @Override
    protected void handleTextMessage(WebSocketSession socket, TextMessage message) {
        Client c;
        synchronized (this) { c = sockets.get(socket.getId()); }
        if (c == null || c.socket != socket) return;
        if (message.getPayloadLength()>16384) {
            close(c,CloseStatus.TOO_BIG_TO_PROCESS);
            return;
        }
        SocketFrames.Input input;
        try {
            input = frames.read(message.getPayload());
        } catch (RuntimeException malformed) {
            close(c,CloseStatus.POLICY_VIOLATION);
            return;
        }
        synchronized (this) {
            if (input != null && input.pong() && c.phase == Phase.ACTIVE && c.pong != null) {
                c.pong.cancel(false);
                c.pong = null;
                return;
            }
            if (input == null || input.pong() || c.phase != Phase.WAITING) {
                close(c,CloseStatus.POLICY_VIOLATION);
                return;
            }
            c.phase = Phase.AUTHENTICATING;
            c.work++;
        }
        try {
            Verified access = auth.verify(input.token());
            if (!"CUSTOMER".equals(access.user().role())) close(c,FORBIDDEN);
            else if (!auth.live(access)) close(c,INVALID);
            else activate(c,access);
        } catch (ApiException badToken) {
            close(c,INVALID);
        } catch (RuntimeException unavailable) {
            close(c,CloseStatus.SERVER_ERROR);
        } finally {
            finished(c);
        }
    }

    private synchronized void activate(Client c, Verified access) {
        if (c.phase != Phase.AUTHENTICATING) return;
        long lifetime = Duration.between(clock.instant(),access.expiry()).toMillis();
        if (lifetime <= 0) {
            close(c,INVALID);
            return;
        }
        var group = customers.computeIfAbsent(access.user().accountId(), id -> new HashSet<>());
        if (group.size() >= 5) {
            close(c,CloseStatus.SERVER_ERROR);
            return;
        }
        c.access = access;
        c.phase = Phase.ACTIVE;
        release(c.ip);
        c.deadline.cancel(false);
        c.deadline = later(() -> close(c,INVALID),lifetime);
        c.heartbeat = timers.scheduleWithFixedDelay(() -> heartbeat(c),heartbeatMs,heartbeatMs,TimeUnit.MILLISECONDS);
        group.add(c);
        enqueue(c, new Frame(frames.ready(access.expiry()),null));
    }

    private synchronized void heartbeat(Client c) {
        if (c.phase != Phase.ACTIVE || c.pingQueued || c.pong != null) return;
        c.pingQueued = true;
        enqueue(c,new Frame(PING,null));
    }

    @Override
    public PushResult pushToCustomer(UUID customerId, NotificationView notice) {
        synchronized (this) {
            if (!customers.containsKey(customerId)) return PushResult.OFFLINE;
        }
        Frame frame;
        try {
            if (notice == null || notice.kind() == null || notice.notificationId() == null) return PushResult.RETRY;
            var message = frames.notice(notice);
            if (message.getPayloadLength() > 65536) return PushResult.RETRY;
            frame = new Frame(message, notice.kind() == NotificationKind.EVENT ? notice.notificationId() : null);
        } catch (RuntimeException invalid) {
            return PushResult.RETRY;
        }
        synchronized (this) {
            var group = customers.get(customerId);
            if (group == null) return PushResult.OFFLINE;
            boolean accepted = false;
            for (Client c : List.copyOf(group)) accepted |= enqueue(c,frame);
            return accepted ? PushResult.ACCEPTED : PushResult.RETRY;
        }
    }

    // Called under the registry lock. A slow receiver cannot fill an unbounded executor queue.
    private boolean enqueue(Client c, Frame frame) {
        int size = frame.message().getPayloadLength();
        if (c.queue.size() >= 100 || c.bytes+size > 262144) {
            close(c,CloseStatus.SERVER_ERROR);
            return false;
        }
        c.bytes += size;
        c.queue.add(frame);
        if (!c.writing) {
            c.writing = true;
            submit(c, () -> drain(c));
        }
        return true;
    }

    private void drain(Client c) {
        try {
            while (true) {
                Frame frame;
                synchronized (this) {
                    if (c.phase != Phase.ACTIVE) return;
                    frame = c.queue.poll();
                    if (frame == null) {
                        c.writing = false;
                        return;
                    }
                    c.bytes -= frame.message().getPayloadLength();
                }
                if (!deliver(c,frame)) return;
            }
        } catch (IOException | RuntimeException ex) {
            close(c,CloseStatus.SERVER_ERROR);
        }
    }

    private boolean deliver(Client c, Frame frame) throws IOException {
        synchronized (this) {
            if (c.phase != Phase.ACTIVE) return false;
            long operation = ++c.operation;
            c.watchdog = later(() -> stalled(c,operation),deliveryMs);
        }
        try {
            if (!auth.live(c.access)) {
                close(c,INVALID);
                return false;
            }
            if (frame.eventNotice() != null) {
                var gate = eligibility.getObject();
                var customer = c.access.user().accountId();
                if (!gate.mayPush(customer,frame.eventNotice())) return true;
                // The event check can block while the customer's account is disabled or the session revoked.
                if (!auth.live(c.access)) {
                    close(c,INVALID);
                    return false;
                }
                // An unfavourite can commit while the database/Redis session check is in flight.
                // Never hold either dependency's locks across a socket write.
                if (!gate.mayPush(customer,frame.eventNotice())) return true;
            }
            return send(c,frame.message());
        } finally {
            synchronized (this) {
                c.watchdog.cancel(false);
                c.watchdog = null;
            }
        }
    }

    private synchronized void stalled(Client c, long operation) {
        if (c.watchdog != null && c.operation == operation) close(c,CloseStatus.SERVER_ERROR);
    }

    private boolean send(Client c, TextMessage message) throws IOException {
        synchronized (this) {
            if (c.phase != Phase.ACTIVE) return false;
            if (!clock.instant().isBefore(c.access.expiry())) {
                close(c,INVALID);
                return false;
            }
            if (message == PING) {
                c.pingQueued = false;
                long pingNumber = ++c.pingNumber;
                c.pong = later(() -> missedPong(c,pingNumber),pongMs);
            }
        }
        c.socket.sendMessage(message);
        return true;
    }

    private synchronized void missedPong(Client c, long pingNumber) {
        if (c.pong != null && c.pingNumber == pingNumber) close(c,MISSED_PONG);
    }

    @EventListener
    public synchronized void loggedOut(SessionEnded event) {
        var active = customers.get(event.accountId());
        if (active == null) return;
        for (Client c : List.copyOf(active)) {
            if (c.access.user().familyId().equals(event.familyId())) close(c,INVALID);
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession socket, BinaryMessage message) {
        discard(socket,CloseStatus.POLICY_VIOLATION);
    }

    @Override
    public void handleTransportError(WebSocketSession socket, Throwable error) {
        discard(socket,CloseStatus.SERVER_ERROR);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) { discard(socket,null); }

    private synchronized void discard(WebSocketSession session, CloseStatus status) {
        var client = sockets.get(session.getId());
        if (client != null && client.socket == session) close(client,status);
    }

    private void release(String ip) {
        waiting.computeIfPresent(ip, (k,n) -> n == 1 ? null : n-1);
    }

    private synchronized void close(Client c, CloseStatus status) {
        if (c.phase == Phase.CLOSED) return;
        sockets.remove(c.socket.getId(),c);
        if (c.phase == Phase.ACTIVE) {
            UUID id = c.access.user().accountId();
            var group = customers.get(id);
            group.remove(c);
            if (group.isEmpty()) customers.remove(id);
        }
        c.phase = Phase.CLOSED;
        c.queue.clear();
        c.deadline.cancel(false);
        if (c.heartbeat != null) c.heartbeat.cancel(false);
        if (c.watchdog != null) c.watchdog.cancel(false);
        if (c.pong != null) c.pong.cancel(false);
        if (status != null) submit(c, () -> {
            try { c.socket.close(status); }
            catch (IOException ignored) { /* Already removed. */ }
        });
        releaseIfIdle(c);
    }

    private void submit(Client c, Runnable action) {
        c.work++;
        io.execute(() -> {
            try {
                action.run();
            } finally {
                finished(c);
            }
        });
    }

    private synchronized void finished(Client c) {
        c.work--;
        releaseIfIdle(c);
    }

    // Retain the slot after deregistration until auth, the writer and transport close have all returned.
    private void releaseIfIdle(Client c) {
        if (c.phase != Phase.CLOSED || c.work != 0) return;
        if (c.access == null) release(c.ip);
        occupied--;
    }

    @PreDestroy
    public void shutdown() {
        synchronized (this) {
            stopping = true;
            for (var c : List.copyOf(sockets.values())) close(c,CloseStatus.GOING_AWAY);
        }
        timers.shutdownNow();
        io.shutdown();
    }
}
