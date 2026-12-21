# Cassandra implementation

This branch adds a Cassandra persistence option while keeping the existing domain model and repository interfaces. The Cassandra adapters implement the same domain ports as the MongoDB adapters and translate domain objects to small flat JSON row payloads. Cassandra tables are built for the application's lookup patterns; references between entities are stored as IDs and resolved by adapters.

## Start the two-node Docker cluster

Run these commands from the project root in PowerShell:

```powershell
docker compose -f Docker/docker-compose.yml up -d cassandra1 cassandra2
docker compose -f Docker/docker-compose.yml ps cassandra1 cassandra2
```

The first start can take a few minutes. Wait until both services are `healthy`. Confirm the cluster has two live nodes:

```powershell
docker compose -f Docker/docker-compose.yml exec cassandra1 nodetool status
```

The status output should show two `UN` nodes (Up/Normal). The app connects through `localhost:9042` and `localhost:9043`. Keyspace and tables are created automatically when the Cassandra session is first opened. To inspect them:

```powershell
docker compose -f Docker/docker-compose.yml exec cassandra1 cqlsh -e "DESCRIBE KEYSPACE esports;"
```

To start the Cassandra demonstration entry point after building:

```powershell
mvn -q -DskipTests package
java -cp target/EsportsTournamentManager-1.0-SNAPSHOT.jar com.esports.CassandraMain
```

The project already has PostgreSQL, MongoDB and Redis services in the same compose file. Starting only `cassandra1 cassandra2` does not start the other databases.

## Run tests

Mapper tests run without Docker:

```powershell
mvn "-Dtest=CassandraMapperTest" test
```

Start the Cassandra services first to run repository CRUD integration tests:

```powershell
mvn "-Dcassandra.integration=true" "-Dtest=CassandraRepositoryIntegrationTest" test
```

The integration test writes uniquely named records, checks CRUD and query projections for all five repositories, verifies relationship mapping, then removes its records. It is skipped in the normal test suite unless `cassandra.integration=true` is supplied.

## Test with one node stopped

With replication factor 2 and `LOCAL_QUORUM`, both replicas are needed for quorum. Stop one node and use `LOCAL_ONE` for the availability/failover run:

```powershell
docker compose -f Docker/docker-compose.yml stop cassandra2
mvn "-Dcassandra.integration=true" "-Dtest=CassandraRepositoryIntegrationTest" "-Dcassandra.read-consistency=LOCAL_ONE" "-Dcassandra.write-consistency=LOCAL_ONE" test
docker compose -f Docker/docker-compose.yml start cassandra2
```

Wait for both nodes to return to `UN` using `nodetool status`. `LOCAL_ONE` lets this two-replica lab cluster keep serving requests with one replica; it is a weaker consistency setting for this run. For normal operation, the configured `LOCAL_QUORUM` settings provide stronger consistency. Cassandra has no primary node: the nodes are peers, and a client can contact either one.

To stop the cluster without removing saved data:

```powershell
docker compose -f Docker/docker-compose.yml stop -t 60 cassandra1 cassandra2
```

## Free memory before the Kafka demonstration

Kafka and Cassandra can use a noticeable amount of memory when run together. After finishing the Cassandra demonstration, stop its two containers before starting Kafka. This preserves the Cassandra data volumes:

```powershell
docker compose -f Docker/docker-compose.yml stop -t 60 cassandra1 cassandra2
docker compose -f Docker/docker-compose.yml ps -a cassandra1 cassandra2
```

The expected state is `exited` for both Cassandra services. The 60-second grace period gives Cassandra time to flush and stop cleanly. To return to the Cassandra demonstration later, run `docker compose -f Docker/docker-compose.yml up -d cassandra1 cassandra2` and wait for both nodes to become healthy.

## Data model and Chebotko-style query tables

Cassandra is query-first: every table supports a known access pattern. The parenthesized columns below are partition keys; following columns are clustering keys. `payload` contains the flat JSON row used by the adapter mapper. ID/reference fields inside payload are not foreign keys; adapters resolve them through the corresponding repository.

```mermaid
flowchart LR
  P1[players_by_id<br/>PK id]
  P2[players_by_nickname<br/>PK nickname]
  P3[players_by_type<br/>PK player_type<br/>CK id]
  P4[players_all<br/>PK bucket<br/>CK id]
  T1[teams_by_id<br/>PK id]
  T2[teams_by_name<br/>PK name]
  T3[teams_by_region<br/>PK region<br/>CK name, id]
  T4[teams_all<br/>PK bucket<br/>CK id]
  U1[tournaments_by_id<br/>PK id]
  U2[tournaments_by_name<br/>PK name]
  U3[tournaments_by_status<br/>PK status<br/>CK id]
  U4[tournaments_all<br/>PK bucket<br/>CK id]
  G1[groups_by_id<br/>PK id]
  G2[groups_by_tournament<br/>PK tournament_id<br/>CK id]
  G3[groups_all<br/>PK bucket<br/>CK id]
  M1[matches_by_id<br/>PK id]
  M2[matches_by_status<br/>PK status<br/>CK match_date, id]
  M3[matches_by_group<br/>PK group_id<br/>CK match_date, id]
  M4[matches_all<br/>PK bucket<br/>CK id]
  P1 --> P2 & P3 & P4
  T1 --> T2 & T3 & T4
  U1 --> U2 & U3 & U4
  G1 --> G2 & G3
  M1 --> M2 & M3 & M4
  T1 -. player IDs .-> P1
  U1 -. registered team IDs .-> T1
  G1 -. tournament/team IDs .-> U1
  M1 -. team/group IDs .-> T1
```

Implemented lookups: players by ID/nickname/type and all players; teams by ID/name/region and all teams; tournaments by ID/name/status and all tournaments; groups by ID/tournament and all groups; matches by ID/status/group and all matches. The `*_all` tables use a single bucket for this classroom-sized app; a production system should choose multiple buckets to prevent a growing hot partition.

| Domain port | Main query tables |
|---|---|
| `PlayerRepository` | `players_by_id`, `players_by_nickname`, `players_by_type`, `players_all` |
| `TeamRepository` | `teams_by_id`, `teams_by_name`, `teams_by_region`, `teams_all` |
| `TournamentRepository` | `tournaments_by_id`, `tournaments_by_name`, `tournaments_by_status`, `tournaments_all` |
| `GroupRepository` | `groups_by_id`, `groups_by_tournament`, `groups_all` |
| `MatchRepository` | `matches_by_id`, `matches_by_status`, `matches_by_group`, `matches_all` |

Writes duplicate a row into several query tables. A change to a lookup key first removes the old projection and then writes the new projection. Cassandra guarantees atomicity for each individual row mutation, not a relational transaction across those different partitions; a process failure between writes can temporarily leave projections out of sync. For this reason the README and test explanation should describe denormalized writes honestly rather than call them cross-table transactions.

## Replication and consistency choices

The provider creates keyspace `esports` with `SimpleStrategy` and replication factor 2 to match the two-node Docker exercise. The intended classroom/production model assumes at least three nodes; in a three-node deployment use replication factor 3 and a network-aware replication strategy (`NetworkTopologyStrategy`).

Default reads and writes use `LOCAL_QUORUM`. With replication factor 2, quorum is 2 replicas. A quorum read and quorum write overlap, giving strong consistency for a single Cassandra partition in normal operation. It also means normal `LOCAL_QUORUM` writes/reads cannot complete while one of these two replicas is unavailable. The stopped-node exercise switches to `LOCAL_ONE` so CRUD can be demonstrated with the remaining replica; this improves availability but no longer gives the same strong-consistency guarantee. Cassandra has no cross-partition transaction, so the guarantee is per partition, not across a set of denormalized tables.

## Main implementation files

- `src/main/resources/cassandra.properties` — contact points, keyspace, replication and default read/write consistency.
- `src/main/resources/cassandra-schema.cql` — tables initialized automatically by `CassandraDatabaseProvider`.
- `src/main/java/com/esports/infrastructure/cassandra/CassandraDatabaseProvider.java` — session, keyspace and schema initialization.
- `src/main/java/com/esports/infrastructure/cassandra/repository` — prepared CQL operations and denormalized projections.
- `src/main/java/com/esports/infrastructure/cassandra/adapter` — domain conversion and reference resolution.
- `src/main/java/com/esports/infrastructure/cassandra/mapper` — flat payload mapping for all five domain types.
- `src/test/java/com/esports/infrastructure/cassandra` — mapper tests and opt-in Cassandra CRUD integration test.
