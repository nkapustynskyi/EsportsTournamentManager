package com.esports.infrastructure.cassandra;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.CqlIdentifier;
import com.datastax.oss.driver.api.core.ConsistencyLevel;
import com.datastax.oss.driver.api.core.DefaultConsistencyLevel;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Creates the Cassandra session, keyspace, and query tables from configuration. */
public final class CassandraDatabaseProvider {
    private static final Properties SETTINGS = loadSettings();
    private static volatile CqlSession session;

    private CassandraDatabaseProvider() { }

    public static CqlSession getSession() {
        if (session == null || session.isClosed()) {
            synchronized (CassandraDatabaseProvider.class) {
                if (session == null || session.isClosed()) session = openSession();
            }
        }
        return session;
    }

    public static void close() {
        synchronized (CassandraDatabaseProvider.class) {
            if (session != null) {
                session.close();
                session = null;
            }
        }
    }

    public static ConsistencyLevel readConsistency() {
        return DefaultConsistencyLevel.valueOf(setting("cassandra.read-consistency", "CASSANDRA_READ_CONSISTENCY", "LOCAL_QUORUM"));
    }

    public static ConsistencyLevel writeConsistency() {
        return DefaultConsistencyLevel.valueOf(setting("cassandra.write-consistency", "CASSANDRA_WRITE_CONSISTENCY", "LOCAL_QUORUM"));
    }

    public static int replicationFactor() {
        return Integer.parseInt(setting("cassandra.replication-factor", "CASSANDRA_REPLICATION_FACTOR", "2"));
    }

    private static CqlSession openSession() {
        List<InetSocketAddress> contactPoints = new ArrayList<>();
        for (String endpoint : setting("cassandra.contact-points", "CASSANDRA_CONTACT_POINTS", "localhost:9042,localhost:9043").split(",")) {
            String[] parts = endpoint.trim().split(":");
            contactPoints.add(new InetSocketAddress(parts[0], Integer.parseInt(parts[1])));
        }
        String datacenter = setting("cassandra.local-datacenter", "CASSANDRA_LOCAL_DATACENTER", "datacenter1");
        String keyspace = setting("cassandra.keyspace", "CASSANDRA_KEYSPACE", "esports");

        CqlSession bootstrap = CqlSession.builder().addContactPoints(contactPoints)
                .withLocalDatacenter(datacenter).build();
        try {
            bootstrap.execute("CREATE KEYSPACE IF NOT EXISTS " + keyspace
                    + " WITH replication = {'class':'SimpleStrategy','replication_factor':"
                    + replicationFactor() + "}");
        } finally {
            bootstrap.close();
        }
        CqlSession connected = CqlSession.builder().addContactPoints(contactPoints)
                .withLocalDatacenter(datacenter).withKeyspace(CqlIdentifier.fromCql(keyspace)).build();
        initializeTables(connected);
        return connected;
    }

    private static void initializeTables(CqlSession connected) {
        try (InputStream input = CassandraDatabaseProvider.class.getClassLoader().getResourceAsStream("cassandra-schema.cql")) {
            if (input == null) throw new IllegalStateException("cassandra-schema.cql was not found on the classpath");
            String keyspace = setting("cassandra.keyspace", "CASSANDRA_KEYSPACE", "esports");
            String cql = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).replace("esports.", keyspace + ".");
            for (String statement : cql.split(";")) {
                if (!statement.isBlank()) connected.execute(statement.trim());
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load Cassandra schema", exception);
        }
    }

    private static String setting(String property, String environment, String fallback) {
        return System.getProperty(property, System.getenv().getOrDefault(environment,
                SETTINGS.getProperty(property, fallback)));
    }

    private static Properties loadSettings() {
        Properties properties = new Properties();
        try (InputStream input = CassandraDatabaseProvider.class.getClassLoader().getResourceAsStream("cassandra.properties")) {
            if (input == null) throw new IllegalStateException("cassandra.properties was not found on the classpath");
            properties.load(input);
            return properties;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load Cassandra configuration", exception);
        }
    }
}
