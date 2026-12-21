package com.esports.infrastructure.cassandra.repository;

import com.esports.infrastructure.cassandra.CassandraRepositorySupport;
import com.esports.infrastructure.cassandra.mapper.CassandraTeamMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraTeamMapper.TeamRow;
import java.util.List;
import java.util.Optional;

/** Query-oriented team storage with projections for name, region, id, and listing. */
public final class CassandraTeamRepository extends CassandraRepositorySupport {
    public void save(Long id, String name, String region, String payload) { put(id, name, region, payload); }
    public void update(Long id, String name, String region, String payload) {
        findById(id).ifPresent(oldPayload -> { TeamRow r = CassandraTeamMapper.fromPayload(oldPayload); remove(r); });
        put(id, name, region, payload);
    }
    public void delete(Long id) { findById(id).ifPresent(p -> remove(CassandraTeamMapper.fromPayload(p))); }
    public Optional<String> findById(Long id) { return payload("SELECT payload FROM teams_by_id WHERE id = ?", id); }
    public Optional<String> findByName(String name) { return payload("SELECT payload FROM teams_by_name WHERE name = ?", name); }
    public List<String> findByRegion(String region) { return payloads("SELECT payload FROM teams_by_region WHERE region = ?", region); }
    public List<String> findAll() { return payloads("SELECT payload FROM teams_all WHERE bucket = 0"); }
    private void put(Long id, String name, String region, String payload) {
        write("INSERT INTO teams_by_id (id,payload) VALUES (?,?)", id, payload);
        write("INSERT INTO teams_by_name (name,id,payload) VALUES (?,?,?)", name, id, payload);
        write("INSERT INTO teams_by_region (region,name,id,payload) VALUES (?,?,?,?)", region, name, id, payload);
        write("INSERT INTO teams_all (bucket,id,payload) VALUES (0,?,?)", id, payload);
    }
    private void remove(TeamRow r) {
        write("DELETE FROM teams_by_id WHERE id = ?", r.id());
        write("DELETE FROM teams_by_name WHERE name = ?", r.name());
        write("DELETE FROM teams_by_region WHERE region = ? AND name = ? AND id = ?", r.region(), r.name(), r.id());
        write("DELETE FROM teams_all WHERE bucket = 0 AND id = ?", r.id());
    }
}
