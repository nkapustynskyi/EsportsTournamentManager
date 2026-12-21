package com.esports.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRebalanceListener;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

/** Separate analytics application: consumes reservation events and stores them in PostgreSQL. */
public final class ReservationConsumerApplication {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicBoolean RUNNING = new AtomicBoolean(true);
    private static final String INSTANCE = env("CONSUMER_INSTANCE", "consumer-local");

    private ReservationConsumerApplication() { }

    public static void main(String[] args) throws Exception {
        String topic = env("KAFKA_TOPIC", "esports.tournament-reservations");
        String group = env("KAFKA_GROUP_ID", "reservation-analytics");
        ReservationEventStore store = new ReservationEventStore(
                env("DB_URL", "jdbc:postgresql://localhost:5433/esportsdb"),
                env("DB_USER", "esports"), env("DB_PASSWORD", "esportspassword"));
        store.initialize();

        Properties config = new Properties();
        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, env("KAFKA_BOOTSTRAP_SERVERS", "localhost:29092,localhost:39092,localhost:49092"));
        config.put(ConsumerConfig.GROUP_ID_CONFIG, group);
        config.put(ConsumerConfig.CLIENT_ID_CONFIG, INSTANCE);
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        config.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        config.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, "20");

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                RUNNING.set(false);
                consumer.wakeup();
            }));
            consumer.subscribe(List.of(topic), new ConsumerRebalanceListener() {
                @Override public void onPartitionsRevoked(Collection<TopicPartition> partitions) {
                    System.out.printf("[%s] revoked partitions=%s%n", INSTANCE, partitions);
                }
                @Override public void onPartitionsAssigned(Collection<TopicPartition> partitions) {
                    System.out.printf("[%s] assigned partitions=%s%n", INSTANCE, partitions);
                }
            });
            System.out.printf("[%s] listening: group=%s topic=%s%n", INSTANCE, group, topic);
            while (RUNNING.get()) {
                try {
                    for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofSeconds(1))) {
                        store.insertOnce(record);
                        TopicPartition partition = new TopicPartition(record.topic(), record.partition());
                        consumer.commitSync(Map.of(partition, new OffsetAndMetadata(record.offset() + 1)));
                        System.out.printf("[%s] stored eventId=%s partition=%d offset=%d%n",
                                INSTANCE, record.key(), record.partition(), record.offset());
                    }
                } catch (org.apache.kafka.common.errors.WakeupException wakeup) {
                    if (RUNNING.get()) throw wakeup;
                }
            }
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static final class ReservationEventStore {
        private final String url;
        private final String user;
        private final String password;
        private ReservationEventStore(String url, String user, String password) {
            this.url = url; this.user = user; this.password = password;
        }

        private Connection connect() throws SQLException { return DriverManager.getConnection(url, user, password); }

        private void initialize() throws SQLException {
            String ddl = """
                    CREATE TABLE IF NOT EXISTS tournament_reservation_events (
                        event_id text PRIMARY KEY,
                        event_type text NOT NULL,
                        tournament_id bigint NOT NULL,
                        tournament_name text NOT NULL,
                        team_id bigint NOT NULL,
                        team_name text NOT NULL,
                        organizer_name text NOT NULL,
                        occurred_at timestamptz NOT NULL,
                        source_topic text NOT NULL,
                        source_partition integer NOT NULL,
                        source_offset bigint NOT NULL,
                        stored_at timestamptz NOT NULL DEFAULT now(),
                        UNIQUE (source_topic, source_partition, source_offset)
                    )
                    """;
            try (Connection connection = connect()) {
                connection.setAutoCommit(false);
                try (var lock = connection.createStatement()) {
                    // The two group members may initialize together; serialize the first DDL operation.
                    lock.execute("SELECT pg_advisory_xact_lock(734921084)");
                }
                try (var statement = connection.createStatement()) {
                    statement.execute(ddl);
                }
                connection.commit();
            } catch (SQLException failure) {
                throw failure;
            }
        }

        private void insertOnce(ConsumerRecord<String, String> record) throws Exception {
            JsonNode event = JSON.readTree(record.value());
            String sql = """
                    INSERT INTO tournament_reservation_events
                        (event_id,event_type,tournament_id,tournament_name,team_id,team_name,organizer_name,
                         occurred_at,source_topic,source_partition,source_offset)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?)
                    ON CONFLICT DO NOTHING
                    """;
            try (Connection connection = connect()) {
                connection.setAutoCommit(false);
                try (PreparedStatement insert = connection.prepareStatement(sql)) {
                    insert.setString(1, requiredText(event, "eventId"));
                    insert.setString(2, requiredText(event, "eventType"));
                    insert.setLong(3, event.path("tournamentId").asLong());
                    insert.setString(4, requiredText(event, "tournamentName"));
                    insert.setLong(5, event.path("teamId").asLong());
                    insert.setString(6, requiredText(event, "teamName"));
                    insert.setString(7, requiredText(event, "organizerName"));
                    insert.setTimestamp(8, Timestamp.from(Instant.parse(requiredText(event, "occurredAt"))));
                    insert.setString(9, record.topic());
                    insert.setInt(10, record.partition());
                    insert.setLong(11, record.offset());
                    insert.executeUpdate();
                    connection.commit();
                } catch (Exception failure) {
                    connection.rollback();
                    throw failure;
                }
            }
        }

        private static String requiredText(JsonNode json, String field) {
            JsonNode value = json.get(field);
            if (value == null || value.isNull() || value.asText().isBlank()) {
                throw new IllegalArgumentException("Kafka reservation event is missing " + field);
            }
            return value.asText();
        }
    }
}
