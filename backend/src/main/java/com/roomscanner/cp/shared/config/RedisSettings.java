package com.roomscanner.cp.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Connection settings for our two Redis servers ({@code cp.redis.*} in application.yml). */
@ConfigurationProperties("cp.redis")
public record RedisSettings(Server auth, Server cache) {

    public record Server(String host, int port, String password) {
    }
}
