package com.esports.infrastructure.cassandra.adapter;

import com.esports.domain.model.Group;
import com.esports.domain.model.Match;
import com.esports.domain.model.MatchStatus;
import com.esports.infrastructure.cassandra.CassandraIdGenerator;
import com.esports.infrastructure.cassandra.mapper.CassandraGroupMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraMatchMapper;
import com.esports.infrastructure.cassandra.mapper.CassandraMatchMapper.MatchRow;
import com.esports.infrastructure.cassandra.repository.CassandraGroupRepository;
import com.esports.infrastructure.cassandra.repository.CassandraMatchRepository;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/** Match adapter. Its group-list mapping receives an already loaded Group to avoid recursion. */
public final class CassandraMatchRepositoryAdapter implements com.esports.domain.repository.MatchRepository {
    private final CassandraMatchRepository repository;
    private final CassandraTeamRepositoryAdapter teams;
    private final CassandraGroupRepository groups;
    public CassandraMatchRepositoryAdapter() { this(new CassandraMatchRepository(), new CassandraTeamRepositoryAdapter(), new CassandraGroupRepository()); }
    public CassandraMatchRepositoryAdapter(CassandraMatchRepository repository, CassandraTeamRepositoryAdapter teams, CassandraGroupRepository groups) { this.repository = repository; this.teams = teams; this.groups = groups; }
    @Override public void save(Match match) { validate(match); if (match.getId() == null) match.setId(CassandraIdGenerator.nextId()); persist(match, false); }
    @Override public void update(Match match) { validate(match); if (match.getId() == null) throw new IllegalArgumentException("Match ID is required for update"); persist(match, true); }
    private void persist(Match m, boolean update) {
        String payload = CassandraMatchMapper.toPayload(m);
        Long groupId = m.getGroup() == null ? null : m.getGroup().getId();
        var date = m.getMatchDate().toInstant(ZoneOffset.UTC);
        if (update) repository.update(m.getId(), m.getStatus(), date, groupId, payload);
        else repository.save(m.getId(), m.getStatus(), date, groupId, payload);
    }
    @Override public void delete(Long id) { repository.delete(id); }
    @Override public Optional<Match> findById(Long id) { return repository.findById(id).map(this::toDomain); }
    @Override public List<Match> findAll() { return repository.findAll().stream().map(this::toDomain).toList(); }
    @Override public List<Match> findByStatus(MatchStatus status) { return repository.findByStatus(status).stream().map(this::toDomain).toList(); }
    @Override public List<Match> findByGroupId(Long groupId) {
        Group group = groups.findById(groupId).map(CassandraGroupMapper::fromPayload).map(CassandraGroupMapper::toDomain)
                .orElseThrow(() -> new IllegalStateException("No group found with id " + groupId));
        return repository.findByGroupId(groupId).stream().map(p -> toDomain(p, group)).toList();
    }
    public List<Match> findByGroupId(Long groupId, Group group) { return repository.findByGroupId(groupId).stream().map(p -> toDomain(p, group)).toList(); }
    private Match toDomain(String payload) { MatchRow row = CassandraMatchMapper.fromPayload(payload); Group group = null;
        if (row.groupId() != null) group = groups.findById(row.groupId()).map(CassandraGroupMapper::fromPayload).map(CassandraGroupMapper::toDomain).orElseThrow(() -> new IllegalStateException("Match references missing group " + row.groupId()));
        return toDomain(payload, group);
    }
    private Match toDomain(String payload, Group group) {
        MatchRow row = CassandraMatchMapper.fromPayload(payload); Match match = CassandraMatchMapper.toDomain(row);
        if (row.team1Id() != null) match.setTeam1(teams.findById(row.team1Id()).orElseThrow(() -> new IllegalStateException("Match references missing team " + row.team1Id())));
        if (row.team2Id() != null) match.setTeam2(teams.findById(row.team2Id()).orElseThrow(() -> new IllegalStateException("Match references missing team " + row.team2Id())));
        match.setGroup(group); return match;
    }
    private void validate(Match m) {
        if (m.getStatus() == null || m.getMatchDate() == null) throw new IllegalArgumentException("Match status and date are required by Cassandra primary keys");
        if (m.getTeam1() != null) teams.requirePersisted(m.getTeam1()); if (m.getTeam2() != null) teams.requirePersisted(m.getTeam2());
        if (m.getGroup() != null && (m.getGroup().getId() == null || groups.findById(m.getGroup().getId()).isEmpty())) throw new IllegalArgumentException("Save referenced group before the match");
    }
}
