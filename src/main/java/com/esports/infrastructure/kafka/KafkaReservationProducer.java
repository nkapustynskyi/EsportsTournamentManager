package com.esports.infrastructure.kafka;

import com.esports.domain.model.Team;
import com.esports.domain.model.Tournament;
import com.esports.integration.kafka.TournamentReservationEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.serialization.StringSerializer;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Publishes a reservation event and waits for Kafka's acknowledgement. */
public final class KafkaReservationProducer implements KafkaReservationPublisher, AutoCloseable {
    private static final String TOPIC_PROPERTY = "kafka.topic";
    private final KafkaProducer<String, String> producer;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String topic;
    private final String organizerName;

    public KafkaReservationProducer() {
        Properties file = loadProperties();
        Properties config = new Properties();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, setting(file, "kafka.bootstrap.servers", "KAFKA_BOOTSTRAP_SERVERS"));
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, "true");
        config.put(ProducerConfig.RETRIES_CONFIG, Integer.toString(Integer.MAX_VALUE));
        config.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, "120000");
        config.put(ProducerConfig.CLIENT_ID_CONFIG, "esports-reservation-producer");
        this.topic = setting(file, TOPIC_PROPERTY, "KAFKA_TOPIC");
        this.organizerName = setting(file, "kafka.organizer.name", "KAFKA_ORGANIZER_NAME");
        this.producer = new KafkaProducer<>(config);
    }

    @Override public RecordMetadata publish(Tournament tournament, Team team) {
        TournamentReservationEvent event = new TournamentReservationEvent(
                UUID.randomUUID().toString(), "TOURNAMENT_TEAM_RESERVED",
                tournament.getId(), tournament.getName(), team.getId(), team.getName(),
                organizerName, Instant.now().toString());
        try {
            String json = objectMapper.writeValueAsString(event);
            return producer.send(new ProducerRecord<>(topic, event.eventId(), json)).get(30, TimeUnit.SECONDS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize tournament reservation event", e);
        } catch (Exception e) {
            throw new IllegalStateException("Kafka did not acknowledge reservation event for team " + team.getId(), e);
        }
    }

    @Override public void close() { producer.close(); }

    private static Properties loadProperties() {
        Properties properties = new Properties();
        try (InputStream input = KafkaReservationProducer.class.getClassLoader().getResourceAsStream("kafka.properties")) {
            if (input == null) throw new IllegalStateException("kafka.properties was not found on the classpath");
            properties.load(input);
            return properties;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read Kafka producer configuration", e);
        }
    }

    private static String setting(Properties file, String key, String environment) {
        return System.getProperty(key, System.getenv().getOrDefault(environment, file.getProperty(key)));
    }
}
