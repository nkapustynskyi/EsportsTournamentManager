package com.esports.infrastructure.cassandra.repository;

import com.esports.domain.model.MatchStatus;
import com.esports.infrastructure.cassandra.CassandraRepositorySupport;
import com.esports.infrastructure.cassandra.mapper.CassandraMatchMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraMatchMapper.MatchRow;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Match storage supports lookup by id, status, and group, plus full listing. */
public final class CassandraMatchRepository extends CassandraRepositorySupport {
    public void save(Long id, MatchStatus status, Instant date, Long groupId, String payload) { put(id, status, date, groupId, payload); }
    public void update(Long id, MatchStatus status, Instant date, Long groupId, String payload) {
        findById(id).ifPresent(p -> remove(CassandraMatchMapper.fromPayload(p)));
        put(id, status, date, groupId, payload);
    }
    public void delete(Long id) { findById(id).ifPresent(p -> remove(CassandraMatchMapper.fromPayload(p))); }
    public Optional<String> findById(Long id) { return payload("SELECT payload FROM matches_by_id WHERE id = ?", id); }
    public List<String> findByStatus(MatchStatus status) { return payloads("SELECT payload FROM matches_by_status WHERE status = ?", status.name()); }
    public List<String> findByGroupId(Long groupId) { return payloads("SELECT payload FROM matches_by_group WHERE group_id = ?", groupId); }
    public List<String> findAll() { return payloads("SELECT payload FROM matches_all WHERE bucket = 0"); }
    public boolean existsTeamId(Long teamId) { return findAll().stream().map(CassandraMatchMapper::fromPayload).anyMatch(r -> teamId.equals(r.team1Id()) || teamId.equals(r.team2Id())); }
    private void put(Long id, MatchStatus status, Instant date, Long groupId, String payload) {
        write("INSERT INTO matches_by_id (id,payload) VALUES (?,?)", id, payload);
        write("INSERT INTO matches_by_status (status,match_date,id,payload) VALUES (?,?,?,?)", status.name(), date, id, payload);
        if (groupId != null) write("INSERT INTO matches_by_group (group_id,match_date,id,payload) VALUES (?,?,?,?)", groupId, date, id, payload);
        write("INSERT INTO matches_all (bucket,id,payload) VALUES (0,?,?)", id, payload);
    }
    private void remove(MatchRow r) {
        write("DELETE FROM matches_by_id WHERE id = ?", r.id());
        if (r.status() != null && r.matchDate() != null) write("DELETE FROM matches_by_status WHERE status = ? AND match_date = ? AND id = ?", r.status(), Instant.parse(r.matchDate()), r.id());
        if (r.groupId() != null && r.matchDate() != null) write("DELETE FROM matches_by_group WHERE group_id = ? AND match_date = ? AND id = ?", r.groupId(), Instant.parse(r.matchDate()), r.id());
        write("DELETE FROM matches_all WHERE bucket = 0 AND id = ?", r.id());
    }
}
