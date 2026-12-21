package com.esports.infrastructure.cassandra.adapter;

import com.esports.domain.model.Team;
import com.esports.domain.model.Tournament;
import com.esports.domain.model.TournamentStatus;
import com.esports.domain.repository.TournamentRepository;
import com.esports.infrastructure.cassandra.CassandraIdGenerator;
import com.esports.infrastructure.cassandra.mapper.CassandraTournamentMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraTournamentMapper.TournamentRow;
import com.esports.infrastructure.cassandra.repository.CassandraTournamentRepository;
import com.esports.infrastructure.cassandra.repository.CassandraGroupRepository;
import java.util.List;
import java.util.Optional;

/** Domain adapter for Cassandra tournaments, hydrating registered team references. */
public final class CassandraTournamentRepositoryAdapter implements TournamentRepository {
    private final CassandraTournamentRepository repository;
    private final CassandraTeamRepositoryAdapter teams;
    private final CassandraGroupRepository groups = new CassandraGroupRepository();
    public CassandraTournamentRepositoryAdapter() { this(new CassandraTournamentRepository(), new CassandraTeamRepositoryAdapter()); }
    public CassandraTournamentRepositoryAdapter(CassandraTournamentRepository repository, CassandraTeamRepositoryAdapter teams) { this.repository = repository; this.teams = teams; }
    @Override public void save(Tournament tournament) { validateTeams(tournament); if (tournament.getId() == null) tournament.setId(CassandraIdGenerator.nextId()); persist(tournament, false); }
    @Override public void update(Tournament tournament) { validateTeams(tournament); if (tournament.getId() == null) throw new IllegalArgumentException("Tournament ID is required for update"); persist(tournament, true); }
    private void persist(Tournament t, boolean update) {
        String payload = CassandraTournamentMapper.toPayload(t);
        if (t.getStatus() == null) throw new IllegalArgumentException("Tournament status is required");
        if (update) repository.update(t.getId(), t.getName(), t.getStatus(), payload);
        else repository.save(t.getId(), t.getName(), t.getStatus(), payload);
    }
    @Override public void delete(Long id) {
        if (!groups.findByTournamentId(id).isEmpty()) throw new IllegalStateException("Cannot delete a tournament that still has groups");
        repository.delete(id);
    }
    @Override public Optional<Tournament> findById(Long id) { return repository.findById(id).map(this::toDomain); }
    @Override public List<Tournament> findAll() { return repository.findAll().stream().map(this::toDomain).toList(); }
    @Override public List<Tournament> findByStatus(TournamentStatus status) { return repository.findByStatus(status).stream().map(this::toDomain).toList(); }
    @Override public Optional<Tournament> findByName(String name) { return repository.findByName(name).map(this::toDomain); }
    private Tournament toDomain(String payload) {
        TournamentRow row = CassandraTournamentMapper.fromPayload(payload);
        Tournament t = CassandraTournamentMapper.toDomain(row);
        for (Long id : row.registeredTeamIds()) t.getRegisteredTeams().add(teams.findById(id).orElseThrow(() -> new IllegalStateException("Tournament references missing team " + id)));
        return t;
    }
    private void validateTeams(Tournament t) { for (Team team : t.getRegisteredTeams()) teams.requirePersisted(team); }
}
