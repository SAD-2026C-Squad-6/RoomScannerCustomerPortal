package com.roomscanner.cp.shared.partner.kafka;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How CP connects to Kafka ({@code cp.kafka.*} in application.yml). There are two brokers: the local one, without a
 * login, and Team 11's, with the login they gave us. {@link #check} refuses every mix of the two, so a test setup can
 * never write to Team 11's broker (#39 §7).
 */
@ConfigurationProperties("cp.kafka")
public record KafkaSettings(boolean enabled, String bootstrapServers, String consumerGroup, String securityProtocol,
        String saslMechanism, String username, String password, String caFile) {

    private static final List<String> LOCAL_HOSTS = List.of("localhost", "127.0.0.1", "kafka-local");
    private static final String SHARED_GROUP = "sea-cp";

    /** Stops the start-up, naming the wrong setting, before any connection is opened. */
    void check(boolean devProfile) {
        if (isBlank(bootstrapServers)) {
            throw refused("KAFKA_BOOTSTRAP_SERVERS is empty.");
        }
        boolean sharedGroup = consumerGroup != null
                && (consumerGroup.equals(SHARED_GROUP) || consumerGroup.startsWith(SHARED_GROUP + "."));
        if (isLocal()) {
            if (!"PLAINTEXT".equals(securityProtocol)) {
                throw refused("KAFKA_SECURITY_PROTOCOL must be PLAINTEXT for the local broker.");
            }
            if (isBlank(consumerGroup) || sharedGroup) {
                throw refused("KAFKA_CONSUMER_GROUP must be sea-cp-local, not the shared group, on the local broker.");
            }
            return;
        }
        if (devProfile) {
            throw refused("the dev profile may only use the local broker, not KAFKA_BOOTSTRAP_SERVERS="
                    + bootstrapServers + ".");
        }
        if (!List.of("SASL_PLAINTEXT", "SASL_SSL").contains(securityProtocol)) {
            throw refused("KAFKA_SECURITY_PROTOCOL must be SASL_PLAINTEXT or SASL_SSL for " + bootstrapServers + ".");
        }
        if (isBlank(username) || isBlank(password)) {
            throw refused("KAFKA_USERNAME and KAFKA_PASSWORD are needed for " + bootstrapServers + ".");
        }
        if (!sharedGroup) {
            throw refused("KAFKA_CONSUMER_GROUP must be sea-cp or start with sea-cp. on Team 11's broker.");
        }
        if ("SASL_SSL".equals(securityProtocol) && !isReadableFile(caFile)) {
            throw refused("SASL_SSL needs Team 11's certificate, but KAFKA_CA_FILE=" + caFile + " is not a file the "
                    + "backend can read. In Docker it is the path inside the container (infra/certs/README.md).");
        }
    }

    /** The connection part, the same for sending, reading and creating topics. */
    Map<String, Object> clientProperties() {
        Map<String, Object> properties = new HashMap<>();
        properties.put("bootstrap.servers", bootstrapServers);
        properties.put("security.protocol", securityProtocol);
        if (securityProtocol.startsWith("SASL_")) {
            properties.put("sasl.mechanism", saslMechanism);
            properties.put("sasl.jaas.config", "org.apache.kafka.common.security.scram.ScramLoginModule required "
                    + "username=\"%s\" password=\"%s\";".formatted(escaped(username), escaped(password)));
        }
        if (securityProtocol.endsWith("SSL") && !isBlank(caFile)) {
            // Team 11's own certificate. Kafka still checks that it belongs to the host we connect to.
            properties.put("ssl.truststore.type", "PEM");
            properties.put("ssl.truststore.location", caFile);
        }
        return properties;
    }

    /** Every address must be local: one shared address in the list is enough to reach the shared broker. */
    private boolean isLocal() {
        return Arrays.stream(bootstrapServers.split(",")).map(String::strip)
                .allMatch(address -> LOCAL_HOSTS.contains(address.replaceFirst(":\\d+$", "")));
    }

    private static boolean isReadableFile(String path) {
        return !isBlank(path) && Files.isRegularFile(Path.of(path)) && Files.isReadable(Path.of(path));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String escaped(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static IllegalStateException refused(String why) {
        return new IllegalStateException("Kafka settings refused: " + why);
    }

    /** Without the login: a record prints every field by default. */
    @Override
    public String toString() {
        return "KafkaSettings[enabled=%s, bootstrapServers=%s, consumerGroup=%s, securityProtocol=%s]"
                .formatted(enabled, bootstrapServers, consumerGroup, securityProtocol);
    }
}
