package com.roomscanner.cp.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Connection settings for the object store, RustFS ({@code cp.object-store.*} in application.yml). */
@ConfigurationProperties("cp.object-store")
public record ObjectStoreSettings(String endpoint, String accessKey, String secretKey, String avatarBucket,
        String region) {
}
