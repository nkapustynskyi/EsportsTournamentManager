package com.esports.infrastructure.cassandra.repository;

import com.esports.domain.model.TournamentStatus;
import com.esports.infrastructure.cassandra.CassandraRepositorySupport;
import com.esports.infrastructure.cassandra.mapper.CassandraTournamentMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraTournamentMapper.TournamentRow;
import java.util.List;
import java.util.Optional;

/** Query-oriented tournament storage with id, name, status, and listing projections. */
public final class CassandraTournamentRepository extends CassandraRepositorySupport {
    public void save(Long id, String name, TournamentStatus status, String payload) { put(id, name, status, payload); }
    public void update(Long id, String name, TournamentStatus status, String payload) {
        findById(id).ifPresent(p -> remove(CassandraTournamentMapper.fromPayload(p)));
        put(id, name, status, payload);
    }
    public void delete(Long id) { findById(id).ifPresent(p -> remove(CassandraTournamentMapper.fromPayload(p))); }
    public Optional<String> findById(Long id) { return payload("SELECT payload FROM tournaments_by_id WHERE id = ?", id); }
    public Optional<String> findByName(String name) { return payload("SELECT payload FROM tournaments_by_name WHERE name = ?", name); }
    public List<String> findByStatus(TournamentStatus status) { return payloads("SELECT payload FROM tournaments_by_status WHERE status = ?", status.name()); }
    public List<String> findAll() { return payloads("SELECT payload FROM tournaments_all WHERE bucket = 0"); }
    public boolean existsRegisteredTeamId(Long teamId) { return findAll().stream().map(CassandraTournamentMapper::fromPayload).anyMatch(r -> r.registeredTeamIds().contains(teamId)); }
    private void put(Long id, String name, TournamentStatus status, String payload) {
        write("INSERT INTO tournaments_by_id (id,payload) VALUES (?,?)", id, payload);
        write("INSERT INTO tournaments_by_name (name,id,payload) VALUES (?,?,?)", name, id, payload);
        write("INSERT INTO tournaments_by_status (status,id,payload) VALUES (?,?,?)", status.name(), id, payload);
        write("INSERT INTO tournaments_all (bucket,id,payload) VALUES (0,?,?)", id, payload);
    }
    private void remove(TournamentRow r) {
        write("DELETE FROM tournaments_by_id WHERE id = ?", r.id());
        write("DELETE FROM tournaments_by_name WHERE name = ?", r.name());
        if (r.status() != null) write("DELETE FROM tournaments_by_status WHERE status = ? AND id = ?", r.status(), r.id());
        write("DELETE FROM tournaments_all WHERE bucket = 0 AND id = ?", r.id());
    }
}
