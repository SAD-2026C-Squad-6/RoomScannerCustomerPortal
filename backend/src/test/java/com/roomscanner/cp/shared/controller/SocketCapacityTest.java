package com.roomscanner.cp.shared.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.roomscanner.cp.shared.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.socket.*;
import org.springframework.web.socket.adapter.standard.StandardWebSocketSession;
import tools.jackson.databind.json.JsonMapper;

class SocketCapacityTest {
    final SocketAuthorization auth = mock(SocketAuthorization.class);
    final CountDownLatch entered = new CountDownLatch(1);
    final CountDownLatch resume = new CountDownLatch(1);
    final CountDownLatch closed = new CountDownLatch(1);
    final Map<String,Object> properties = new HashMap<>();
    final StandardWebSocketSession socket = mock(StandardWebSocketSession.class);
    final NotificationSocket handler = new NotificationSocket(auth,mock(ObjectProvider.class),
            JsonMapper.builder().build(),Clock.systemUTC(),30000,60000,250,1);
    final TextMessage first = new TextMessage("{\"type\":\"auth\",\"accessToken\":\"test\"}");

    @BeforeEach
    void connect() throws Exception {
        when(socket.getId()).thenReturn("one");
        when(socket.getAttributes()).thenReturn(Map.of("source","ip"));
        var nativeSocket = mock(jakarta.websocket.Session.class);
        when(socket.getNativeSession(jakarta.websocket.Session.class)).thenReturn(nativeSocket);
        when(nativeSocket.getUserProperties()).thenReturn(properties);
        doAnswer(call -> { closed.countDown(); return null; }).when(socket).close(any(CloseStatus.class));
        var principal = new CurrentPrincipal(UUID.randomUUID(),"CUSTOMER",UUID.randomUUID());
        var access = new AccessTokens.Verified(principal, UUID.randomUUID(),1,Instant.now().plusSeconds(300));
        when(auth.verify("test")).thenReturn(access);
        when(auth.live(access)).thenReturn(true);
        handler.afterConnectionEstablished(socket);
    }

    @AfterEach
    void cleanup() {
        resume.countDown();
        handler.shutdown();
    }

    @Test
    void admissionStaysBoundedWhileTransportWriteSurvivesTheDeadline() throws Exception {
        assertThat(properties).containsEntry("org.apache.tomcat.websocket.BLOCKING_SEND_TIMEOUT",250L);
        doAnswer(call -> {
            entered.countDown();
            resume.await(5,TimeUnit.SECONDS);
            return null;
        }).when(socket).sendMessage(any());
        handler.handleMessage(socket,first);
        assertThat(entered.await(2,TimeUnit.SECONDS)).isTrue();
        assertThat(closed.await(2,TimeUnit.SECONDS)).isTrue();
        for (int i=0; i<100; i++) assertThat(handler.hasCapacity("other")).isFalse();
        resume.countDown();
        org.awaitility.Awaitility.await().atMost(3,TimeUnit.SECONDS).until(() -> handler.hasCapacity("other"));
    }

    @Test
    void disconnectDuringAuthenticationCannotRecycleAnOccupiedSlot() throws Exception {
        when(auth.live(any())).thenAnswer(call -> {
            entered.countDown();
            resume.await(5,TimeUnit.SECONDS);
            return true;
        });
        try (var io = Executors.newVirtualThreadPerTaskExecutor()) {
            var task = io.submit(() -> { handler.handleMessage(socket,first); return null; });
            assertThat(entered.await(2,TimeUnit.SECONDS)).isTrue();
            handler.afterConnectionClosed(socket,CloseStatus.NORMAL);
            assertThat(handler.hasCapacity("other")).isFalse();
            resume.countDown();
            task.get(2,TimeUnit.SECONDS);
            assertThat(handler.hasCapacity("other")).isTrue();
            verify(socket,never()).sendMessage(any());
        }
    }
}
