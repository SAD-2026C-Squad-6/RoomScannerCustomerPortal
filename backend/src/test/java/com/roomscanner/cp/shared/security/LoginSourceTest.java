package com.roomscanner.cp.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class LoginSourceTest {
    @Test
    void onlyAnExplicitProxyCanSeparateMultipleSources() {
        var proxy = new LoginSource("192.0.2.2");
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.1");
        request.addHeader("X-Forwarded-For", "192.0.2.8");
        assertThat(proxy.of(request)).isEqualTo("192.0.2.1");
        request.setRemoteAddr("192.0.2.2");
        assertThat(proxy.of(request)).isEqualTo("192.0.2.8");
        request.removeHeader("X-Forwarded-For");
        request.addHeader("X-Forwarded-For", "192.0.2.9");
        assertThat(proxy.of(request)).isEqualTo("192.0.2.9");
    }
}
