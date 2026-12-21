package com.esports.infrastructure.cassandra.adapter;

import com.esports.domain.model.Group;
import com.esports.domain.model.Match;
import com.esports.domain.model.Team;
import com.esports.domain.repository.GroupRepository;
import com.esports.infrastructure.cassandra.CassandraIdGenerator;
import com.esports.infrastructure.cassandra.mapper.CassandraGroupMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraGroupMapper.GroupRow;
import com.esports.infrastructure.cassandra.repository.CassandraGroupRepository;
import com.esports.infrastructure.cassandra.repository.CassandraMatchRepository;
import java.util.List;
import java.util.Optional;

/** Group adapter resolves tournament, team, and match references from their repositories. */
public final class CassandraGroupRepositoryAdapter implements GroupRepository {
    private final CassandraGroupRepository repository;
    private final CassandraTournamentRepositoryAdapter tournaments;
    private final CassandraTeamRepositoryAdapter teams;
    private final CassandraMatchRepositoryAdapter matches;
    private final CassandraMatchRepository matchRows;
    public CassandraGroupRepositoryAdapter() {
        this(new CassandraGroupRepository(), new CassandraTournamentRepositoryAdapter(), new CassandraTeamRepositoryAdapter(), new CassandraMatchRepositoryAdapter(), new CassandraMatchRepository());
    }
    public CassandraGroupRepositoryAdapter(CassandraGroupRepository repository, CassandraTournamentRepositoryAdapter tournaments, CassandraTeamRepositoryAdapter teams, CassandraMatchRepositoryAdapter matches, CassandraMatchRepository matchRows) {
        this.repository = repository; this.tournaments = tournaments; this.teams = teams; this.matches = matches; this.matchRows = matchRows;
    }
    @Override public void save(Group group) { validate(group); if (group.getId() == null) group.setId(CassandraIdGenerator.nextId()); persist(group, false); }
    @Override public void update(Group group) { validate(group); if (group.getId() == null) throw new IllegalArgumentException("Group ID is required for update"); persist(group, true); }
    private void persist(Group group, boolean update) {
        String payload = CassandraGroupMapper.toPayload(group); Long tournamentId = group.getTournament() == null ? null : group.getTournament().getId();
        if (update) repository.update(group.getId(), tournamentId, payload); else repository.save(group.getId(), tournamentId, payload);
    }
    @Override public void delete(Long id) {
        if (!matchRows.findByGroupId(id).isEmpty()) throw new IllegalStateException("Cannot delete a group that still has matches");
        repository.delete(id);
    }
    @Override public Optional<Group> findById(Long id) { return repository.findById(id).map(this::toDomain); }
    @Override public List<Group> findAll() { return repository.findAll().stream().map(this::toDomain).toList(); }
    @Override public List<Group> findByTournamentId(Long tournamentId) { return repository.findByTournamentId(tournamentId).stream().map(this::toDomain).toList(); }
    private Group toDomain(String payload) {
        GroupRow row = CassandraGroupMapper.fromPayload(payload); Group group = CassandraGroupMapper.toDomain(row);
        if (row.tournamentId() != null) group.setTournament(tournaments.findById(row.tournamentId()).orElseThrow(() -> new IllegalStateException("Group references missing tournament " + row.tournamentId())));
        for (Long id : row.teamIds()) group.getTeams().add(teams.findById(id).orElseThrow(() -> new IllegalStateException("Group references missing team " + id)));
        group.getMatches().addAll(matches.findByGroupId(group.getId(), group));
        return group;
    }
    private void validate(Group group) {
        if (group.getTournament() != null && (group.getTournament().getId() == null || tournaments.findById(group.getTournament().getId()).isEmpty())) throw new IllegalArgumentException("Save referenced tournament before the group");
        for (Team team : group.getTeams()) teams.requirePersisted(team);
        for (Match match : group.getMatches()) if (match.getId() == null || matchRows.findById(match.getId()).isEmpty()) throw new IllegalArgumentException("Save referenced matches before updating the group");
    }
}
