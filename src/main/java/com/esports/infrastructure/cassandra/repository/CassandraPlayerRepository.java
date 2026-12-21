package com.esports.infrastructure.cassandra.repository;

import com.esports.infrastructure.cassandra.CassandraRepositorySupport;
import com.esports.infrastructure.cassandra.mapper.CassandraPlayerMapper.PlayerRow;
import com.esports.infrastructure.cassandra.mapper.CassandraPlayerMapper;
import java.util.List;
import java.util.Optional;

/** Query-oriented Cassandra tables for player-by-id, nickname, type, and full listing. */
public final class CassandraPlayerRepository extends CassandraRepositorySupport {
    public void save(Long id, String nickname, String type, String payload) {
        put(id, nickname, type, payload);
    }
    public void update(Long id, String nickname, String type, String payload) {
        findById(id).ifPresent(old -> {
            PlayerRow row = CassandraPlayerMapper.readRow(old);
            remove(id, row.nickname(), row.type());
        });
        put(id, nickname, type, payload);
    }
    public void delete(Long id) {
        findById(id).ifPresent(old -> {
            PlayerRow row = CassandraPlayerMapper.readRow(old);
            remove(id, row.nickname(), row.type());
        });
    }
    public Optional<String> findById(Long id) { return payload("SELECT payload FROM players_by_id WHERE id = ?", id); }
    public Optional<String> findByNickname(String nickname) { return payload("SELECT payload FROM players_by_nickname WHERE nickname = ?", nickname); }
    public List<String> findByType(String type) { return payloads("SELECT payload FROM players_by_type WHERE player_type = ?", type); }
    public List<String> findAll() { return payloads("SELECT payload FROM players_all WHERE bucket = 0"); }
    private void put(Long id, String nickname, String type, String payload) {
        write("INSERT INTO players_by_id (id,payload) VALUES (?,?)", id, payload);
        write("INSERT INTO players_by_nickname (nickname,id,payload) VALUES (?,?,?)", nickname, id, payload);
        write("INSERT INTO players_by_type (player_type,id,payload) VALUES (?,?,?)", type, id, payload);
        write("INSERT INTO players_all (bucket,id,payload) VALUES (0,?,?)", id, payload);
    }
    private void remove(Long id, String nickname, String type) {
        write("DELETE FROM players_by_id WHERE id = ?", id);
        write("DELETE FROM players_by_nickname WHERE nickname = ?", nickname);
        write("DELETE FROM players_by_type WHERE player_type = ? AND id = ?", type, id);
        write("DELETE FROM players_all WHERE bucket = 0 AND id = ?", id);
    }
}
