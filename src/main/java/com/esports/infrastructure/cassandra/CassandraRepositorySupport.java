package com.esports.infrastructure.cassandra;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.BoundStatement;
import com.datastax.oss.driver.api.core.cql.PreparedStatement;
import com.datastax.oss.driver.api.core.cql.ResultSet;
import com.datastax.oss.driver.api.core.cql.Row;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Shared prepared-statement helpers; values are bound rather than concatenated into CQL. */
public abstract class CassandraRepositorySupport {
    protected final CqlSession session;
    protected CassandraRepositorySupport() { this(CassandraDatabaseProvider.getSession()); }
    protected CassandraRepositorySupport(CqlSession session) { this.session = session; }

    protected ResultSet read(String cql, Object... values) {
        PreparedStatement prepared = session.prepare(cql);
        BoundStatement statement = prepared.bind(values).setConsistencyLevel(CassandraDatabaseProvider.readConsistency());
        return session.execute(statement);
    }

    protected void write(String cql, Object... values) {
        PreparedStatement prepared = session.prepare(cql);
        BoundStatement statement = prepared.bind(values).setConsistencyLevel(CassandraDatabaseProvider.writeConsistency());
        session.execute(statement);
    }

    protected Optional<String> payload(String cql, Object... values) {
        Row row = read(cql, values).one();
        return row == null ? Optional.empty() : Optional.ofNullable(row.getString("payload"));
    }

    protected List<String> payloads(String cql, Object... values) {
        List<String> rows = new ArrayList<>();
        for (Row row : read(cql, values)) rows.add(row.getString("payload"));
        return rows;
    }
}
