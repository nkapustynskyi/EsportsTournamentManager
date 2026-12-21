package com.esports.infrastructure.cassandra;

import com.esports.domain.model.*;
import com.esports.infrastructure.cassandra.mapper.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class CassandraMapperTest {
    @Test void playerMapperPreservesBothSubtypes() {
        Player pro = new ProPlayer(11L, "mapper-pro", "AWPer", new BigDecimal("1200.50"), "Sponsor");
        Player proCopy = CassandraPlayerMapper.toDomain(CassandraPlayerMapper.toPayload(pro));
        assertInstanceOf(ProPlayer.class, proCopy);
        assertEquals(new BigDecimal("1200.50"), ((ProPlayer) proCopy).getSalary());
        Player amateur = new AmateurPlayer(12L, "mapper-am", "Support", "Gold", 40);
        Player amateurCopy = CassandraPlayerMapper.toDomain(CassandraPlayerMapper.toPayload(amateur));
        assertInstanceOf(AmateurPlayer.class, amateurCopy);
        assertEquals(40, ((AmateurPlayer) amateurCopy).getHoursPlayed());
    }

    @Test void teamMapperPreservesPlayerIds() {
        Team team = new Team(20L, "mapper-team", "EU");
        team.getPlayers().add(new ProPlayer(11L, "one", "AWPer", BigDecimal.ONE, "X"));
        var row = CassandraTeamMapper.fromPayload(CassandraTeamMapper.toPayload(team));
        assertEquals(20L, row.id()); assertEquals(java.util.List.of(11L), row.playerIds());
    }

    @Test void tournamentMapperPreservesSubtypeStatusAndTeamIds() {
        OnlineTournament tournament = new OnlineTournament(30L, "mapper-cup", LocalDate.now(), LocalDate.now().plusDays(1), BigDecimal.TEN, 8, "https://example.test", "EU");
        tournament.setStatus(TournamentStatus.REGISTRATION_OPEN);
        tournament.getRegisteredTeams().add(new Team(20L, "mapper-team", "EU"));
        Tournament copy = CassandraTournamentMapper.toDomain(CassandraTournamentMapper.fromPayload(CassandraTournamentMapper.toPayload(tournament)));
        assertInstanceOf(OnlineTournament.class, copy); assertEquals(TournamentStatus.REGISTRATION_OPEN, copy.getStatus());
        assertEquals(java.util.List.of(20L), CassandraTournamentMapper.fromPayload(CassandraTournamentMapper.toPayload(tournament)).registeredTeamIds());
    }

    @Test void groupAndMatchMappersPreserveRelationshipIdsAndTime() {
        Tournament tournament = new LanTournament(30L, "cup", LocalDate.now(), LocalDate.now().plusDays(1), BigDecimal.TEN, 8, "Arena", "Warsaw");
        Group group = new Group(40L, "A", tournament); group.getTeams().add(new Team(20L, "team", "EU"));
        var groupRow = CassandraGroupMapper.fromPayload(CassandraGroupMapper.toPayload(group));
        assertEquals(30L, groupRow.tournamentId()); assertEquals(java.util.List.of(20L), groupRow.teamIds());
        Match match = new Match(50L, new Team(20L, "team", "EU"), new Team(21L, "team2", "EU"), LocalDateTime.of(2026, 12, 8, 12, 30), "Final");
        match.setGroup(group); match.setResult(2, 1);
        Match copy = CassandraMatchMapper.toDomain(CassandraMatchMapper.fromPayload(CassandraMatchMapper.toPayload(match)));
        assertEquals(match.getMatchDate(), copy.getMatchDate()); assertEquals(2, copy.getTeam1Score());
        assertEquals(40L, CassandraMatchMapper.fromPayload(CassandraMatchMapper.toPayload(match)).groupId());
    }
}
