package com.roomscanner.cp.shared.config;

import java.net.URI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * The S3 client for avatars. RustFS speaks the S3 protocol, so this is the normal AWS S3 client pointed at
 * our own server. Path-style URLs ({@code host:9000/avatars/...}) because a local server has no wildcard domain.
 */
@Configuration(proxyBeanMethods = false)
public class ObjectStoreConfig {

    @Bean(destroyMethod = "close")
    S3Client s3Client(ObjectStoreSettings settings) {
        return S3Client.builder()
                .endpointOverride(URI.create(settings.endpoint()))
                .region(Region.of(settings.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(settings.accessKey(), settings.secretKey())))
                .forcePathStyle(true)
                .build();
    }
}
