package com.roomscanner.cp.account.repository;

import com.roomscanner.cp.shared.config.ObjectStoreSettings;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Repository
public class AvatarStore {
    private final S3Client client;
    private final S3Presigner signer;
    private final String bucket;

    public AvatarStore(S3Client client, S3Presigner signer, ObjectStoreSettings settings) {
        this.client = client;
        this.signer = signer;
        this.bucket = settings.avatarBucket();
    }

    public String put(UUID id, byte[] jpeg) {
        String key = "customers/" + id + "/" + UUID.randomUUID() + ".jpg";
        var request = PutObjectRequest.builder().bucket(bucket).key(key).contentType("image/jpeg")
                .cacheControl("private, no-store")
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(5))).build();
        try {
            client.putObject(request, RequestBody.fromBytes(jpeg));
            return key;
        } catch (SdkException failure) {
            // RustFS may have stored the bytes before the response was lost. SQL has not seen this key.
            discard(key);
            throw failure;
        }
    }

    public String signedUrl(String key) {
        if (key == null) return null;
        var signed = signer.presignGetObject(r -> r.signatureDuration(Duration.ofMinutes(15))
                .getObjectRequest(g -> g.bucket(bucket).key(key)));
        if (!signed.isBrowserExecutable()) {
            throw software.amazon.awssdk.core.exception.SdkClientException.create("Browser GET requires extra headers");
        }
        return signed.url().toString();
    }

    public void discard(String key) {
        if (key == null) return;
        try {
            client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key)
                    .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(2))).build());
        } catch (RuntimeException ex) {
            LoggerFactory.getLogger(AvatarStore.class).warn("Avatar cleanup failed, check for unreferenced objects");
        }
    }
}
