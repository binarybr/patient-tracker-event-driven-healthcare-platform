package com.patienttracker.notification.config;

import com.patienttracker.notification.kafka.AppointmentEvent;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.support.serializer.JsonDeserializer;

import java.util.HashMap;
import java.util.Map;

/**
 * Kafka consumer wiring for appointment events. Every {@code @KafkaListener} here uses the
 * {@link #kafkaListenerContainerFactory()} bean, which deserializes JSON payloads straight
 * into {@link AppointmentEvent}. Note the producer (appointment-service) and this consumer
 * keep their own copies of the event record, decoupling the two services' code.
 */
@Configuration
@EnableKafka
public class KafkaConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Bean
    public ConsumerFactory<String, AppointmentEvent> consumerFactory() {
        // Always deserialize to AppointmentEvent regardless of any type header the producer
        // may (or may not) send; trusting all packages is acceptable here because both ends
        // are first-party services on a private broker.
        JsonDeserializer<AppointmentEvent> deserializer = new JsonDeserializer<>(AppointmentEvent.class);
        deserializer.setRemoveTypeHeaders(false);
        deserializer.addTrustedPackages("*");
        deserializer.setUseTypeMapperForKey(true);

        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "notification-service");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JsonDeserializer.class);

        return new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(), deserializer);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, AppointmentEvent> kafkaListenerContainerFactory() {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, AppointmentEvent>();
        factory.setConsumerFactory(consumerFactory());
        // Three concurrent consumers per listener to process events in parallel.
        factory.setConcurrency(3);
        return factory;
    }
}
