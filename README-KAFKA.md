# Apache Kafka: tournament reservation events

This add-on connects the existing MongoDB/Redis application to a three-broker Kafka cluster. In this esports project, a “reservation” means registering a team for a tournament. The MongoDB application publishes an event after the tournament update succeeds. A separate consumer application stores each received event in PostgreSQL for later analysis.

## Requirements and layout

- Docker Desktop running.
- Java 17 and Maven available on the host for the producer application and Maven tests.
- Cassandra stopped before starting Kafka to reduce memory use; see the Kafka preparation section in `README-CASSANDRA.md`.
- The Windows `hosts` entry from the MongoDB setup must resolve `mongo-rs.local` to `127.0.0.1`, because the host application connects to the MongoDB replica set through that name.
- Kafka broker definitions, topic initialization and consumer instances: `Docker/docker-compose.yml`.
- Producer configuration: `src/main/resources/kafka.properties`.
- Separate consumer application: `kafka-consumer/`.

Commands below are for PowerShell from the project root.

## Start the services

First stop Cassandra, if it is running:

```powershell
docker compose -f Docker/docker-compose.yml stop cassandra1 cassandra2
```

Start the MongoDB replica set, Redis, PostgreSQL and the three Kafka brokers. The MongoDB initializer configures the replica set; Kafka's initializer creates the topic after all three brokers are healthy.

```powershell
docker compose -f Docker/docker-compose.yml up -d db mongo1 mongo2 mongo3 mongo-init redis kafka1 kafka2 kafka3 kafka-init
docker compose -f Docker/docker-compose.yml ps
```

Check that all three Kafka brokers are healthy and that the one-shot `kafka-init` service exited successfully. Inspect the topic and its three partitions:

```powershell
docker compose -f Docker/docker-compose.yml exec kafka1 /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka1:19092 --describe --topic esports.tournament-reservations
```

The topic has 3 partitions and replication factor 3. The consumer group has two consumers, so when both are running, one consumer receives two partitions and the other receives one. Kafka assigns every partition to at most one consumer within a group. With three consumers, each can own one partition. A fourth would remain idle.

Build the host application and the separate consumer image, then start both consumer instances in the same group:

```powershell
mvn -DskipTests package
docker compose -f Docker/docker-compose.yml --profile kafka-consumers up -d --build kafka-consumer-1 kafka-consumer-2
```

Check group membership and partition assignments:

```powershell
docker compose -f Docker/docker-compose.yml exec kafka1 /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka1:19092 --describe --group reservation-analytics --members --verbose
docker compose -f Docker/docker-compose.yml logs kafka-consumer-1 kafka-consumer-2
```

The logs show `assigned partitions=...` for each instance. The CLI's verbose output shows each member and its assigned topic partitions. Since there are 3 partitions and 2 active group members, the expected distribution is 2+1; which instance gets which partitions is decided by Kafka and can vary after a rebalance.

## Produce a reservation from the application

The simplest end-to-end demonstration creates valid demo players and a team, saves them to MongoDB, creates a tournament, registers the team, persists the updated tournament, and publishes the event to Kafka:

```powershell
java -jar target/EsportsTournamentManager-1.0-SNAPSHOT.jar --demo-reservation
```

The console prints the created tournament/team IDs and Kafka topic, partition and offset. The application uses its MongoDB and Redis configuration as before. Kafka connection settings are externalized in `src/main/resources/kafka.properties`; environment variables can override them.

For existing persisted entities, register a team with:

```powershell
java -jar target/EsportsTournamentManager-1.0-SNAPSHOT.jar --reserve <tournamentId> <teamId>
```

## Event format

The producer sends JSON, keyed by `eventId`, to `esports.tournament-reservations`:

```json
{
  "eventId": "unique-event-uuid",
  "eventType": "TOURNAMENT_TEAM_RESERVED",
  "tournamentId": 12,
  "tournamentName": "Demo Cup",
  "teamId": 34,
  "teamName": "Demo Team",
  "organizerName": "Esports Tournament Manager",
  "occurredAt": "2026-12-12T10:15:30Z"
}
```

The event contains the tournament and team identifiers and names, event type and time, plus the organizer name required by the assignment. `TournamentReservationEvent` defines this schema and `KafkaReservationProducer` serializes it as JSON.

## Inspect persisted events after restart

Consumer logs should show the event id, partition and offset being stored. Query PostgreSQL for recent events:

```powershell
docker compose -f Docker/docker-compose.yml exec db psql -U esports -d esportsdb -c "SELECT event_id,event_type,tournament_name,team_name,organizer_name,source_topic,source_partition,source_offset FROM tournament_reservation_events ORDER BY stored_at DESC LIMIT 10;"
```

To demonstrate restart behavior, note the count, stop and restart both consumers, and query again. Kafka may redeliver records if a consumer stopped after the PostgreSQL commit but before committing its Kafka offset; the table's unique `event_id` and `(source_topic, source_partition, source_offset)` constraints make those redeliveries no-ops, so the database has one row per event:

```powershell
docker compose -f Docker/docker-compose.yml exec db psql -U esports -d esportsdb -c "SELECT count(*) FROM tournament_reservation_events;"
docker compose -f Docker/docker-compose.yml stop kafka-consumer-1 kafka-consumer-2
docker compose -f Docker/docker-compose.yml --profile kafka-consumers up -d kafka-consumer-1 kafka-consumer-2
docker compose -f Docker/docker-compose.yml exec db psql -U esports -d esportsdb -c "SELECT count(*) FROM tournament_reservation_events;"
```

A normal restart may resume at the next offset without replaying any records. An unchanged count alone does not prove deduplication. The consumer disables automatic offset commits. It commits the PostgreSQL transaction first and commits the Kafka offset only after the insert succeeds. This provides an exactly-once **database effect** through idempotent inserts; Kafka and PostgreSQL are not participating in one distributed transaction, so transport delivery itself is at least once.

## Tests

Use disposable local databases for the full suite. Integration tests can modify stored data.

```powershell
mvn test
```

Run just the producer decorator test without Docker.

```powershell
mvn "-Dtest=KafkaPublishingTournamentRepositoryTest" test
```

The consumer is a separate Maven project. Build it directly with:

```powershell
mvn -f kafka-consumer/pom.xml package
```

The integration demonstration is the complete path from a new reservation in the MongoDB application through Kafka to the PostgreSQL analytics table. The two consumer containers also make the group membership and partition assignments observable without needing to start two host JVM processes.

## Stop Kafka

Stop containers without deleting their data:

```powershell
docker compose -f Docker/docker-compose.yml --profile kafka-consumers stop kafka-consumer-1 kafka-consumer-2
docker compose -f Docker/docker-compose.yml stop kafka-init kafka1 kafka2 kafka3
```

Do not use `docker compose down -v` unless you intend to delete the stored Kafka and database volumes.
