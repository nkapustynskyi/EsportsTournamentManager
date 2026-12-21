package com.esports.infrastructure.cassandra.repository;

import com.esports.infrastructure.cassandra.CassandraRepositorySupport;
import com.esports.infrastructure.cassandra.mapper.CassandraGroupMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraGroupMapper.GroupRow;
import java.util.List;
import java.util.Optional;

/** Group storage supports lookup by id and tournament id. */
public final class CassandraGroupRepository extends CassandraRepositorySupport {
    public void save(Long id, Long tournamentId, String payload) { put(id, tournamentId, payload); }
    public void update(Long id, Long tournamentId, String payload) {
        findById(id).ifPresent(p -> remove(CassandraGroupMapper.fromPayload(p)));
        put(id, tournamentId, payload);
    }
    public void delete(Long id) { findById(id).ifPresent(p -> remove(CassandraGroupMapper.fromPayload(p))); }
    public Optional<String> findById(Long id) { return payload("SELECT payload FROM groups_by_id WHERE id = ?", id); }
    public List<String> findByTournamentId(Long tournamentId) { return payloads("SELECT payload FROM groups_by_tournament WHERE tournament_id = ?", tournamentId); }
    public List<String> findAll() { return payloads("SELECT payload FROM groups_all WHERE bucket = 0"); }
    public boolean existsTeamId(Long teamId) { return findAll().stream().map(CassandraGroupMapper::fromPayload).anyMatch(r -> r.teamIds().contains(teamId)); }
    private void put(Long id, Long tournamentId, String payload) {
        write("INSERT INTO groups_by_id (id,payload) VALUES (?,?)", id, payload);
        if (tournamentId != null) write("INSERT INTO groups_by_tournament (tournament_id,id,payload) VALUES (?,?,?)", tournamentId, id, payload);
        write("INSERT INTO groups_all (bucket,id,payload) VALUES (0,?,?)", id, payload);
    }
    private void remove(GroupRow r) {
        write("DELETE FROM groups_by_id WHERE id = ?", r.id());
        if (r.tournamentId() != null) write("DELETE FROM groups_by_tournament WHERE tournament_id = ? AND id = ?", r.tournamentId(), r.id());
        write("DELETE FROM groups_all WHERE bucket = 0 AND id = ?", r.id());
    }
}
