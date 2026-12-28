package com.roomscanner.fakepp;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;

/**
 * Keeps the fake away from Team 11's broker (plan §7). It runs on the final settings, before any bean exists, so no
 * Kafka connection is ever opened when one fails:
 * <ol>
 * <li>only a broker on this machine or in this Compose project ({@code kafka-local}, {@code localhost},
 * {@code 127.0.0.1});</li>
 * <li>no login of any kind: any Kafka SASL, SSL, JAAS, username or password setting stops it;</li>
 * <li>its own consumer group, never {@code sea-pp} or {@code sea-cp}.</li>
 * </ol>
 */
class LocalBrokerCheck implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    static final Set<String> LOCAL_HOSTS = Set.of("kafka-local", "localhost", "127.0.0.1");
    private static final List<String> LOGIN_WORDS = List.of("sasl", "ssl", "jaas", "username", "password");
    /** Every place Spring Kafka takes a broker address from; a client uses the most specific one. */
    static final List<String> ADDRESS_KEYS = List.of("spring.kafka.bootstrap-servers",
            "spring.kafka.consumer.bootstrap-servers", "spring.kafka.producer.bootstrap-servers",
            "spring.kafka.admin.bootstrap-servers", "spring.kafka.streams.bootstrap-servers",
            "spring.kafka.properties.bootstrap.servers", "spring.kafka.consumer.properties.bootstrap.servers",
            "spring.kafka.producer.properties.bootstrap.servers", "spring.kafka.admin.properties.bootstrap.servers");

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        check(event.getEnvironment());
    }

    static void check(ConfigurableEnvironment environment) {
        if (environment.getProperty("spring.kafka.bootstrap-servers", "").isBlank()) {
            throw new IllegalStateException("FAKE PP: spring.kafka.bootstrap-servers is empty.");
        }
        Set<String> keys = new java.util.LinkedHashSet<>(ADDRESS_KEYS);
        for (var source : environment.getPropertySources()) {
            if (source instanceof EnumerablePropertySource<?> names) {
                // Any other spelling too, for example an environment variable or a client-specific property.
                Arrays.stream(names.getPropertyNames()).filter(LocalBrokerCheck::isAddressSetting).forEach(keys::add);
            }
        }
        for (String key : keys) {
            String servers = environment.getProperty(key, "");
            for (String address : servers.split(",")) {
                String host = address.trim().replaceFirst(":\\d+$", "").toLowerCase(Locale.ROOT);
                if (!host.isEmpty() && !LOCAL_HOSTS.contains(host)) {
                    throw new IllegalStateException("FAKE PP: refuses the broker " + address.trim() + " (" + key
                            + "). It only runs against the local broker (kafka-local:9092 or localhost:29092).");
                }
            }
        }
        for (var source : environment.getPropertySources()) {
            if (source instanceof EnumerablePropertySource<?> names) {
                Arrays.stream(names.getPropertyNames())
                        .filter(LocalBrokerCheck::isLoginSetting)
                        .findFirst()
                        .ifPresent(name -> {
                            throw new IllegalStateException("FAKE PP: refuses to start with the setting " + name
                                    + ". The local broker needs no login.");
                        });
            }
        }
        String protocol = environment.getProperty("spring.kafka.security.protocol", "PLAINTEXT");
        if (!"PLAINTEXT".equalsIgnoreCase(protocol)) {
            throw new IllegalStateException("FAKE PP: refuses the security protocol " + protocol + ".");
        }
        String group = environment.getProperty("spring.kafka.consumer.group-id", "");
        if (group.startsWith("sea-")) {
            throw new IllegalStateException("FAKE PP: refuses the consumer group " + group + ".");
        }
    }

    /** A Kafka setting (property or environment variable) that names a broker address. */
    private static boolean isAddressSetting(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("kafka") && lower.contains("bootstrap");
    }

    /** A Kafka setting (property or environment variable) that would log in to a broker. */
    private static boolean isLoginSetting(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("kafka") && LOGIN_WORDS.stream().anyMatch(lower::contains);
    }
}
