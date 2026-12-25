package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KafkaSettingsTest {

    @ParameterizedTest
    @ValueSource(strings = {"localhost:29092", "127.0.0.1:29092", "kafka-local:9092"})
    void theLocalBrokerNeedsNoLogin(String address) {
        KafkaSettings settings = local(address, "sea-cp-local");
        assertThatCode(() -> settings.check(true)).doesNotThrowAnyException();
        assertThat(settings.clientProperties()).containsEntry("bootstrap.servers", address)
                .containsEntry("security.protocol", "PLAINTEXT").doesNotContainKey("sasl.jaas.config");
    }

    @Test
    void team11sBrokerIsUsedWithTheLogin() {
        KafkaSettings settings = shared("192.168.1.20:9092", "sea-cp", "SASL_PLAINTEXT", "cp", "secret", "");
        assertThatCode(() -> settings.check(false)).doesNotThrowAnyException();
        assertThat(settings.clientProperties()).containsEntry("security.protocol", "SASL_PLAINTEXT")
                .containsEntry("sasl.mechanism", "SCRAM-SHA-512")
                .containsEntry("sasl.jaas.config", "org.apache.kafka.common.security.scram.ScramLoginModule required "
                        + "username=\"cp\" password=\"secret\";");
    }

    @Test
    void quotesAndBackslashesInThePasswordCannotBreakTheLoginLine() {
        KafkaSettings settings = shared("broker:9092", "sea-cp", "SASL_PLAINTEXT", "cp", "a\"b\\c", "");
        assertThat((String) settings.clientProperties().get("sasl.jaas.config"))
                .endsWith("password=\"a\\\"b\\\\c\";");
    }

    @Test
    void tlsUsesTeam11sCertificateAndStillChecksTheHostName() {
        KafkaSettings settings = shared("broker:9092", "sea-cp", "SASL_SSL", "cp", "secret", "C:/keys/ca.pem");
        assertThat(settings.clientProperties()).containsEntry("ssl.truststore.type", "PEM")
                .containsEntry("ssl.truststore.location", "C:/keys/ca.pem")
                .doesNotContainKey("ssl.endpoint.identification.algorithm");
    }

    @Test
    void theDevProfileNeverReachesTeam11sBroker() {
        assertRefused(shared("192.168.1.20:9092", "sea-cp", "SASL_PLAINTEXT", "cp", "secret", ""), true, "dev");
    }

    @Test
    void anotherBrokerWithoutALoginIsRefused() {
        assertRefused(local("192.168.1.20:9092", "sea-cp-local"), false, "KAFKA_SECURITY_PROTOCOL");
        assertRefused(local("localhost:29092,192.168.1.20:9092", "sea-cp-local"), false, "KAFKA_SECURITY_PROTOCOL");
        assertRefused(shared("192.168.1.20:9092", "sea-cp", "SASL_PLAINTEXT", "cp", "", ""), false, "KAFKA_PASSWORD");
    }

    @Test
    void theConsumerGroupFollowsTheBroker() {
        assertRefused(local("localhost:29092", "sea-cp"), true, "KAFKA_CONSUMER_GROUP");
        assertRefused(shared("broker:9092", "sea-cp-local", "SASL_PLAINTEXT", "cp", "secret", ""), false,
                "KAFKA_CONSUMER_GROUP");
        assertThatCode(() -> shared("broker:9092", "sea-cp.demo", "SASL_PLAINTEXT", "cp", "secret", "").check(false))
                .doesNotThrowAnyException();
    }

    @Test
    void thePasswordIsNeverPrinted() {
        assertThat(shared("broker:9092", "sea-cp", "SASL_PLAINTEXT", "cp", "secret", "").toString())
                .doesNotContain("secret");
    }

    private static void assertRefused(KafkaSettings settings, boolean devProfile, String namedSetting) {
        assertThatThrownBy(() -> settings.check(devProfile)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(namedSetting);
    }

    private static KafkaSettings local(String address, String group) {
        return new KafkaSettings(true, address, group, "PLAINTEXT", "SCRAM-SHA-512", "", "", "");
    }

    private static KafkaSettings shared(String address, String group, String protocol, String user, String password,
            String caFile) {
        return new KafkaSettings(true, address, group, protocol, "SCRAM-SHA-512", user, password, caFile);
    }
}
