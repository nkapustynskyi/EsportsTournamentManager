package com.esports.infrastructure.cassandra;

import java.util.concurrent.ThreadLocalRandom;

/** Generates positive Long keys compatible with the existing domain model. */
public final class CassandraIdGenerator {
    private CassandraIdGenerator() { }
    public static long nextId() {
        return ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    }
}
