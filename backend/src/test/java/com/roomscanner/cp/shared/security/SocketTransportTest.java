package com.roomscanner.cp.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class SocketTransportTest {
    private final LoginSource source = new LoginSource("127.0.0.1");
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/ws/notifications");

    @Test
    void acceptsNativeTlsOrOneHttpsValueFromTheConfiguredPeer() {
        request.setSecure(true);
        assertThat(new LoginSource("").secureTransport(request)).isTrue();
        request.setSecure(false);
        request.setRemoteAddr("127.0.0.1");
        assertThat(source.secureTransport(request)).isFalse();
        request.addHeader("X-Forwarded-Proto", "https");
        assertThat(source.secureTransport(request)).isTrue();
        assertThat(new LoginSource("").secureTransport(request)).isFalse();
        request.setRemoteAddr("192.0.2.42");
        assertThat(source.secureTransport(request)).isFalse();
    }

    @Test
    void rejectsPlainHttpOrAnAmbiguousForwardedScheme() {
        request.setRemoteAddr("127.0.0.1");
        for (String value : new String[]{"http", "https, http", "https,https"}) {
            request.removeHeader("X-Forwarded-Proto");
            request.addHeader("X-Forwarded-Proto", value);
            assertThat(source.secureTransport(request)).isFalse();
        }
        request.removeHeader("X-Forwarded-Proto");
        request.addHeader("X-Forwarded-Proto", "https");
        request.addHeader("X-Forwarded-Proto", "http");
        assertThat(source.secureTransport(request)).isFalse();
    }
}
