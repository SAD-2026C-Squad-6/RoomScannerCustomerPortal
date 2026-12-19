package com.roomscanner.cp.shared.config;

import com.roomscanner.cp.shared.controller.NotificationSocket;
import com.roomscanner.cp.shared.security.*;
import java.time.Clock;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.http.server.*;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

@Configuration(proxyBeanMethods = false)
@Profile("live-notifications")
@EnableWebSocket
public class LiveNotifications implements WebSocketConfigurer, HandshakeInterceptor {
    private final AccountKeys keys;
    private final LoginSource source;
    private final NotificationSocket handler;
    private final Clock clock;
    private final Map<String, Window> handshakes = new HashMap<>();

    public LiveNotifications(AccountKeys keys, LoginSource source, NotificationSocket handler, Clock clock) {
        this.keys = keys;
        this.source = source;
        this.handler = handler;
        this.clock = clock;
    }

    @Bean
    ServletServerContainerFactoryBean socketLimits() {
        var container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(16384);
        container.setMaxBinaryMessageBufferSize(16384);
        container.setAsyncSendTimeout(10000L);
        return container;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler,"/ws/notifications")
                .addInterceptors(this).setAllowedOrigins(keys.origin());
    }

    @Bean
    FilterRegistrationBean<SocketExtensionsFilter> disableSocketExtensions() {
        var bean = new FilterRegistrationBean<>(new SocketExtensionsFilter());
        bean.addUrlPatterns("/ws/notifications");
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return bean;
    }

    private record Window(long until, int count) {}

    private synchronized boolean admit(String ip) {
        long now = clock.millis();
        handshakes.values().removeIf(window -> window.until() <= now);
        if (handshakes.size() >= 4096 && !handshakes.containsKey(ip)) return false;
        var current = handshakes.getOrDefault(ip,new Window(now + 60000,0));
        if (current.count() >= 40) return false;
        handshakes.put(ip, new Window(current.until(),current.count()+1));
        return true;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler handler, Map<String,Object> attributes) {
        var headers = request.getHeaders();
        if (!(request instanceof ServletServerHttpRequest servlet)
                || !List.of(keys.origin()).equals(headers.get("Origin"))
                || !"/ws/notifications".equals(request.getURI().getRawPath())
                || request.getURI().getRawQuery() != null || headers.containsHeader("Sec-WebSocket-Protocol")
                || headers.containsHeader("Authorization")
                || (!keys.local() && !source.secureTransport(servlet.getServletRequest()))) {
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }
        String ip = source.of(servlet.getServletRequest());
        if (!admit(ip) || !this.handler.hasCapacity(ip)) {
            response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            return false;
        }
        attributes.put("source", ip);
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler handler, Exception failure) {}
}
