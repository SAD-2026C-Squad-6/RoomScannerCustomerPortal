package com.roomscanner.cp.shared.config;

import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;

/** Shows {@code objectStore} in /actuator/health: UP when the avatar bucket can be reached. */
@Component("objectStore")
class ObjectStoreHealthIndicator extends AbstractHealthIndicator {

    private final S3Client s3;
    private final ObjectStoreSettings settings;

    ObjectStoreHealthIndicator(S3Client s3, ObjectStoreSettings settings) {
        super("Object store health check failed");
        this.s3 = s3;
        this.settings = settings;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        s3.headBucket(b -> b.bucket(settings.avatarBucket()));
        builder.up();
    }
}
