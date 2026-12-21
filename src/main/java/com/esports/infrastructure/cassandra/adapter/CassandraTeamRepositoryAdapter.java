package com.esports.infrastructure.cassandra.adapter;

import com.esports.domain.model.Player;
import com.esports.domain.model.Team;
import com.esports.domain.repository.PlayerRepository;
import com.esports.domain.repository.TeamRepository;
import com.esports.infrastructure.cassandra.CassandraIdGenerator;
import com.esports.infrastructure.cassandra.mapper.CassandraTeamMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraTeamMapper.TeamRow;
import com.esports.infrastructure.cassandra.repository.CassandraTeamRepository;
import com.esports.infrastructure.cassandra.repository.CassandraTournamentRepository;
import com.esports.infrastructure.cassandra.repository.CassandraGroupRepository;
import com.esports.infrastructure.cassandra.repository.CassandraMatchRepository;
import java.util.List;
import java.util.Optional;

/** Maps teams and resolves their separately stored players through the domain port. */
public final class CassandraTeamRepositoryAdapter implements TeamRepository {
    private final CassandraTeamRepository repository;
    private final PlayerRepository players;
    private final CassandraTournamentRepository tournaments = new CassandraTournamentRepository();
    private final CassandraGroupRepository groups = new CassandraGroupRepository();
    private final CassandraMatchRepository matches = new CassandraMatchRepository();
    public CassandraTeamRepositoryAdapter() { this(new CassandraTeamRepository(), new CassandraPlayerRepositoryAdapter()); }
    public CassandraTeamRepositoryAdapter(CassandraTeamRepository repository, PlayerRepository players) { this.repository = repository; this.players = players; }
    @Override public void save(Team team) { validatePlayers(team); if (team.getId() == null) team.setId(CassandraIdGenerator.nextId()); persist(team, false); }
    @Override public void update(Team team) { validatePlayers(team); if (team.getId() == null) throw new IllegalArgumentException("Team ID is required for update"); persist(team, true); }
    private void persist(Team team, boolean update) {
        String payload = CassandraTeamMapper.toPayload(team);
        if (update) repository.update(team.getId(), team.getName(), team.getRegion(), payload);
        else repository.save(team.getId(), team.getName(), team.getRegion(), payload);
    }
    @Override public void delete(Long id) {
        if (tournaments.existsRegisteredTeamId(id) || groups.existsTeamId(id) || matches.existsTeamId(id))
            throw new IllegalStateException("Cannot delete a team referenced by tournaments, groups, or matches");
        repository.delete(id);
    }
    @Override public Optional<Team> findById(Long id) { return repository.findById(id).map(this::toDomain); }
    @Override public List<Team> findAll() { return repository.findAll().stream().map(this::toDomain).toList(); }
    @Override public Optional<Team> findByName(String name) { return repository.findByName(name).map(this::toDomain); }
    @Override public List<Team> findByRegion(String region) { return repository.findByRegion(region).stream().map(this::toDomain).toList(); }
    public Long requirePersisted(Team team) {
        if (team == null || team.getId() == null || repository.findById(team.getId()).isEmpty()) throw new IllegalArgumentException("Referenced team must be saved before it is linked");
        return team.getId();
    }
    private Team toDomain(String payload) {
        TeamRow row = CassandraTeamMapper.fromPayload(payload);
        Team team = CassandraTeamMapper.toDomain(row);
        for (Long playerId : row.playerIds()) {
            Player player = players.findById(playerId).orElseThrow(() -> new IllegalStateException("Team references missing player " + playerId));
            team.getPlayers().add(player);
        }
        return team;
    }
    private void validatePlayers(Team team) {
        if (team.getPlayers() == null) return;
        for (Player player : team.getPlayers()) if (player.getId() == null || players.findById(player.getId()).isEmpty()) throw new IllegalArgumentException("Save referenced players before saving the team");
    }
}
