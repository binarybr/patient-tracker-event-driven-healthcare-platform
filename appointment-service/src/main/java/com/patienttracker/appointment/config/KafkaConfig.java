package com.patienttracker.appointment.config;

import com.patienttracker.appointment.kafka.AppointmentEvent;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.HashMap;
import java.util.Map;

/**
 * Kafka producer wiring plus topic creation for appointment events. The {@code NewTopic} beans
 * make the four topics auto-create on startup so consumers can subscribe immediately. Producer
 * settings favour durability ({@code acks=all}, retries) since these events drive notifications.
 */
@Configuration
public class KafkaConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Bean
    public ProducerFactory<String, AppointmentEvent> producerFactory() {
        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        // acks=all + retries: don't lose an event to a transient broker hiccup.
        props.put(ProducerConfig.ACKS_CONFIG, "all");
        props.put(ProducerConfig.RETRIES_CONFIG, 3);
        // No type headers: the consumer is configured to deserialize to its own AppointmentEvent.
        props.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        return new DefaultKafkaProducerFactory<>(props);
    }

    @Bean
    public KafkaTemplate<String, AppointmentEvent> kafkaTemplate() {
        return new KafkaTemplate<>(producerFactory());
    }

    @Bean
    public NewTopic appointmentCreatedTopic() {
        return TopicBuilder.name("appointment.created").partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic appointmentCancelledTopic() {
        return TopicBuilder.name("appointment.cancelled").partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic appointmentCompletedTopic() {
        return TopicBuilder.name("appointment.completed").partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic appointmentReminderTopic() {
        return TopicBuilder.name("appointment.reminder").partitions(3).replicas(1).build();
    }
}
