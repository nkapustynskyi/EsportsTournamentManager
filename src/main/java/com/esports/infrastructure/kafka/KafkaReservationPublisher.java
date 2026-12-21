package com.esports.infrastructure.kafka;

import com.esports.domain.model.Team;
import com.esports.domain.model.Tournament;
import org.apache.kafka.clients.producer.RecordMetadata;

/** Publishes a reservation event; kept as a port so the repository decorator can be tested without Kafka. */
public interface KafkaReservationPublisher {
    RecordMetadata publish(Tournament tournament, Team team);
}
