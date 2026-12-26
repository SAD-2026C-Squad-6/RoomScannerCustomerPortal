package com.roomscanner.cp.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Only the configured nginx peer overwrites X-Forwarded-For with the actual client IP. */
@Component
public class LoginSource {
    private final String proxy;

    public LoginSource(@Value("${cp.auth.trusted-proxy:}") String proxy) {
        this.proxy = proxy;
    }

    public String of(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        String address = request.getHeader("X-Forwarded-For");
        if (proxy.isBlank() || address == null || !address.matches("[a-fA-F0-9:.]{2,45}")) return peer;
        try {
            if (Arrays.stream(InetAddress.getAllByName(proxy)).anyMatch(ip -> ip.getHostAddress().equals(peer))) {
                return InetAddress.ofLiteral(address).getHostAddress();
            }
        } catch (UnknownHostException | IllegalArgumentException ignored) {
            // Direct and unresolved callers share the peer quota. Do not trust their header.
        }
        return peer;
    }
}
