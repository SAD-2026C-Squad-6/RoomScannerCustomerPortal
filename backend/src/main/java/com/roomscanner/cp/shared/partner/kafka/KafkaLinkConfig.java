package com.roomscanner.cp.shared.partner.kafka;

import java.time.Duration;
import java.util.Map;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.config.TopicConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.LoggingProducerListener;
import org.springframework.kafka.support.ProducerListener;

/**
 * The connection to Kafka, only when {@code cp.kafka.enabled=true}. Spring Boot builds the {@code KafkaTemplate} and
 * the {@code @KafkaListener} support from the factories here. Messages are plain JSON text, so no Java class names
 * travel to Team 11.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "cp.kafka.enabled", havingValue = "true")
class KafkaLinkConfig {

    @Bean
    InitializingBean kafkaSettingsCheck(KafkaSettings settings, Environment environment) {
        return () -> settings.check(environment.acceptsProfiles(Profiles.of("dev")));
    }

    @Bean
    ProducerFactory<Object, Object> partnerProducerFactory(KafkaSettings settings) {
        Map<String, Object> properties = settings.clientProperties();
        properties.put(CommonClientConfigs.CLIENT_ID_CONFIG, settings.consumerGroup());
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.ACKS_CONFIG, "all");
        properties.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        // Kafka's defaults wait up to 2 minutes. A customer waits 5 s, and our own resends come after that (#37 §7).
        properties.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 2_000);
        properties.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 2_000);
        properties.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 4_000);
        return new DefaultKafkaProducerFactory<>(properties);
    }

    @Bean
    ConsumerFactory<Object, Object> partnerConsumerFactory(KafkaSettings settings) {
        Map<String, Object> properties = settings.clientProperties();
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, settings.consumerGroup());
        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        // A first start reads what is already there: a booking outcome must not be skipped.
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        // Keep looking for a broker whose name isn't known yet (Compose without it). By default the first failed look-up
        // stops the listener, and with it the whole backend at start-up.
        properties.put(CommonClientConfigs.BOOTSTRAP_RESOLVE_TIMEOUT_MS_CONFIG, Duration.ofDays(365).toMillis());
        return new DefaultKafkaConsumerFactory<>(properties);
    }

    @Bean
    KafkaAdmin partnerAdmin(KafkaSettings settings) {
        KafkaAdmin admin = new KafkaAdmin(settings.clientProperties());
        admin.setOperationTimeout(10);
        admin.setAutoCreate(false);                 // it tries only once, at start-up: CpEventsTopicSetup keeps trying
        admin.setFatalIfBrokerNotAvailable(true);   // every failed try is an exception, so that class can report it
        return admin;
    }

    /** Team 11 creates the other six (their answer A5); {@link CpEventsTopicSetup} creates this one if it is missing. */
    @Bean
    NewTopic cpEventsTopic() {
        return TopicBuilder.name(PartnerTopics.CP_EVENTS).partitions(1).replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(Duration.ofDays(7).toMillis()))
                .build();
    }

    @Bean
    CpEventsTopicSetup cpEventsTopicSetup(KafkaAdmin partnerAdmin) {
        return new CpEventsTopicSetup(partnerAdmin);
    }

    /** Logs a failed send without the message itself, which can hold customer data. */
    @Bean
    ProducerListener<Object, Object> partnerProducerListener() {
        LoggingProducerListener<Object, Object> listener = new LoggingProducerListener<>();
        listener.setIncludeContents(false);
        return listener;
    }
}
