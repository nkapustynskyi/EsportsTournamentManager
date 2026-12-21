# Esports Tournament Manager

A Java 17 command-line application for managing players, teams, tournaments, groups and matches. The main demo registers a team in MongoDB, publishes the registration to Kafka and records it in PostgreSQL for analytics.

I built this university project to explore how storage choices affect the same domain model. I implemented repository adapters for different databases, measured when Redis helps player lookups and built a separate Kafka consumer that handles duplicate deliveries.

[Build and test](#build-and-test) · [Run the registration demo](#run-the-registration-demo) · [Redis benchmark](#redis-benchmark) · [Cassandra guide](README-CASSANDRA.md) · [Kafka guide](README-KAFKA.md)

## How a team registration works

```mermaid
flowchart LR
    CLI[Java CLI] --> Players[Player repository]
    Players -->|Check by ID| Redis[(Redis)]
    Players -->|Cache miss| Mongo[(MongoDB)]
    CLI --> Teams[Tournament repository]
    Teams -->|1. Save registration| Mongo
    Teams -->|2. Publish event| Kafka[Kafka]
    Kafka --> Worker[Analytics consumer]
    Worker -->|Insert event| SQL[(PostgreSQL)]
```

1. The [CLI](src/main/java/com/esports/Main.java) loads the team and tournament. The tournament tracks its registered teams.
2. On update, the [publishing decorator](src/main/java/com/esports/infrastructure/kafka/KafkaPublishingTournamentRepository.java) compares team IDs before and after the change. Once the write succeeds, it publishes a `TOURNAMENT_TEAM_RESERVED` event for each newly added team. Editing an unrelated tournament field should produce no registrations.
3. Two instances of the [analytics consumer](kafka-consumer/src/main/java/com/esports/analytics/ReservationConsumerApplication.java) share three partitions of `esports.tournament-reservations`. Each event includes the team and tournament details needed for reporting.
4. The consumer commits the PostgreSQL transaction before committing its Kafka offset. If it crashes between those steps, Kafka can deliver the record again. Unique constraints on the event ID and the topic/partition/offset tuple let PostgreSQL ignore the duplicate.

**Failure boundary.** A MongoDB write can succeed while the subsequent Kafka publish fails. Consumer deduplication handles redelivery, but it cannot recover an event that never reached Kafka. My next improvement would be a transactional outbox to persist pending events alongside tournament updates.

## Build and test

Install **JDK 17** and **Maven 3.9**. Run the following from the repository root in PowerShell. These selected tests work without Docker.

```powershell
mvn "-Dtest=CassandraMapperTest,KafkaPublishingTournamentRepositoryTest,RedisCachingPlayerRepositoryTest,RedisPlayerCacheTest" package
mvn -f kafka-consumer/pom.xml package
```

The first command tests Cassandra mapping, registration event selection and Redis caching, then packages the CLI. The second builds the standalone analytics worker. The full test suite includes database tests that modify data. Use disposable local databases for integration testing.

## Run the registration demo

Build the JAR first. Start Docker with Compose v2 and use the local development settings in [docker-compose.yml](Docker/docker-compose.yml). The services use development credentials and should stay on a local machine.

### 1. Configure replica set discovery

The Java application runs on the host. MongoDB advertises its replica set members under `mongo-rs.local`, so add the following line to `C:\Windows\System32\drivers\etc\hosts` on Windows or `/etc/hosts` on Linux and macOS if it is missing.

```text
127.0.0.1 mongo-rs.local
```

### 2. Start the services

```powershell
docker compose -f Docker/docker-compose.yml up -d db mongo1 mongo2 mongo3 mongo-init redis kafka1 kafka2 kafka3 kafka-init
docker compose -f Docker/docker-compose.yml ps -a
```

Wait for both `mongo-init` and `kafka-init` to exit with code 0. If either fails, inspect its logs with `docker compose -f Docker/docker-compose.yml logs mongo-init kafka-init`.

```powershell
docker compose -f Docker/docker-compose.yml --profile kafka-consumers up -d --build kafka-consumer-1 kafka-consumer-2
```

### 3. Register a team and verify the result

```powershell
java -jar target/EsportsTournamentManager-1.0-SNAPSHOT.jar --demo-reservation
```

This creates sample players, a team and a tournament, then registers the team. Once a consumer processes the event, the following query should show the registration and its Kafka coordinates.

```powershell
docker compose -f Docker/docker-compose.yml exec db psql -U esports -d esportsdb -c "SELECT tournament_name, team_name, source_partition, source_offset FROM tournament_reservation_events ORDER BY stored_at DESC LIMIT 5;"
```

Run the JAR without arguments to list teams and tournaments. To register an existing team, pass `--reserve <tournamentId> <teamId>` with numeric IDs. See the [Kafka guide](README-KAFKA.md) for the JSON payload, consumer group inspection and restart checks.

### 4. Stop the demo

```powershell
docker compose -f Docker/docker-compose.yml --profile kafka-consumers down
```

This keeps named volumes. Avoid `down -v` if you want to keep the data.

## Redis benchmark

I wrapped the MongoDB player repository in a [cache-aside decorator](src/main/java/com/esports/infrastructure/redis/RedisCachingPlayerRepository.java). It checks Redis for player IDs, falls back to MongoDB if Redis is unavailable and invalidates cached entries after writes. The configured TTL is five minutes.

| Player lookup | Mean time per operation | Compared with direct MongoDB |
| --- | ---: | ---: |
| Direct MongoDB | 2.43 ms | Baseline |
| Redis hit | 1.45 ms | 40% lower |
| Redis miss | 3.98 ms | 64% higher |

A hit saved about 0.98 ms, while a miss cost an extra 1.55 ms. This makes the hit rate important when deciding whether to cache a workload. These figures come from one [recorded JMH run](benchmark-results/redis-cache-jmh-2026-11-25.json) on November 25, 2026. The [benchmark](src/jmh/java/com/esports/benchmark/PlayerRepositoryCacheBenchmark.java) measures repository lookups only. It does not measure tournament registration latency.

## Alternative persistence implementations

I kept [domain objects](src/main/java/com/esports/domain/model) and [repository interfaces](src/main/java/com/esports/domain/repository) separate from the storage adapters. Each entry point wires its dependencies explicitly, without Spring.

| Entry point | What it demonstrates |
| --- | --- |
| [Main](src/main/java/com/esports/Main.java) | MongoDB replica set, Redis caching and Kafka registration events |
| [PostgreSQLMain](src/main/java/com/esports/PostgreSQLMain.java) | Relational persistence with JPA and Hibernate, separate from the analytics worker |
| [CassandraMain](src/main/java/com/esports/CassandraMain.java) | Query-specific tables for all five repositories on a two-node cluster |

For Cassandra, I designed the [schema](src/main/resources/cassandra-schema.cql) around reads. For example, looking up a player by nickname uses `players_by_nickname`, while listing matches by status uses `matches_by_status`. The trade-off is that writes must keep multiple copies in sync.

### Run Cassandra independently

Stop the registration demo first to free memory. Start only Cassandra and check that both nodes report `UN` (Up/Normal).

```powershell
docker compose -f Docker/docker-compose.yml up -d cassandra1 cassandra2
docker compose -f Docker/docker-compose.yml exec cassandra1 nodetool status
```

Once both nodes are ready, run the demo and the opt-in integration test.

```powershell
java -cp target/EsportsTournamentManager-1.0-SNAPSHOT.jar com.esports.CassandraMain
mvn "-Dcassandra.integration=true" "-Dtest=CassandraRepositoryIntegrationTest" test
docker compose -f Docker/docker-compose.yml stop cassandra1 cassandra2
```

With replication factor 2, `LOCAL_QUORUM` requires both replicas. The [Cassandra guide](README-CASSANDRA.md) explains how to stop one node and observe the effect on availability.
