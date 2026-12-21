package com.esports.infrastructure.cassandra.adapter;

import com.esports.domain.model.Player;
import com.esports.domain.repository.PlayerRepository;
import com.esports.infrastructure.cassandra.CassandraIdGenerator;
import com.esports.infrastructure.cassandra.mapper.CassandraPlayerMapper;
import com.esports.infrastructure.cassandra.repository.CassandraPlayerRepository;
import java.util.List;
import java.util.Optional;

/** Domain adapter converting Player objects to Cassandra query rows and back. */
public final class CassandraPlayerRepositoryAdapter implements PlayerRepository {
    private final CassandraPlayerRepository repository;
    public CassandraPlayerRepositoryAdapter() { this(new CassandraPlayerRepository()); }
    public CassandraPlayerRepositoryAdapter(CassandraPlayerRepository repository) { this.repository = repository; }
    @Override public void save(Player player) {
        if (player.getId() == null) player.setId(CassandraIdGenerator.nextId());
        repository.save(player.getId(), player.getNickname(), player.getPlayerType(), CassandraPlayerMapper.toPayload(player));
    }
    @Override public void update(Player player) {
        requireId(player.getId());
        repository.update(player.getId(), player.getNickname(), player.getPlayerType(), CassandraPlayerMapper.toPayload(player));
    }
    @Override public void delete(Long id) { repository.delete(id); }
    @Override public Optional<Player> findById(Long id) { return repository.findById(id).map(CassandraPlayerMapper::toDomain); }
    @Override public List<Player> findAll() { return repository.findAll().stream().map(CassandraPlayerMapper::toDomain).toList(); }
    @Override public Optional<Player> findByNickname(String nickname) { return repository.findByNickname(nickname).map(CassandraPlayerMapper::toDomain); }
    @Override public List<Player> findByPlayerType(String type) { return repository.findByType(type).stream().map(CassandraPlayerMapper::toDomain).toList(); }
    private static void requireId(Long id) { if (id == null) throw new IllegalArgumentException("Player ID is required for update"); }
}
