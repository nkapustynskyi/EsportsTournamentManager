package com.esports.infrastructure.cassandra;

import com.esports.domain.model.*;
import com.esports.infrastructure.cassandra.adapter.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** End-to-end CRUD test. Enable with -Dcassandra.integration=true after starting Docker Cassandra. */
class CassandraRepositoryIntegrationTest {
    private CassandraPlayerRepositoryAdapter players;
    private CassandraTeamRepositoryAdapter teams;
    private CassandraTournamentRepositoryAdapter tournaments;
    private CassandraGroupRepositoryAdapter groups;
    private CassandraMatchRepositoryAdapter matches;

    @BeforeEach void connectWhenRequested() {
        assumeTrue(Boolean.getBoolean("cassandra.integration"), "Set -Dcassandra.integration=true to run Cassandra integration tests");
        CassandraDatabaseProvider.getSession();
        players = new CassandraPlayerRepositoryAdapter();
        teams = new CassandraTeamRepositoryAdapter();
        tournaments = new CassandraTournamentRepositoryAdapter();
        groups = new CassandraGroupRepositoryAdapter();
        matches = new CassandraMatchRepositoryAdapter();
    }

    @Test void allRepositoriesSupportCrudAndRelationshipMapping() {
        String suffix = UUID.randomUUID().toString();
        Player p1 = new ProPlayer(null, "pro-" + suffix, "AWPer", new BigDecimal("100.00"), "Sponsor");
        Player p2 = new AmateurPlayer(null, "am-" + suffix, "Support", "Gold", 80);
        Player p3 = new AmateurPlayer(null, "am3-" + suffix, "Rifler", "Platinum", 120);
        players.save(p1); players.save(p2); players.save(p3);
        assertTrue(players.findById(p1.getId()).isPresent());
        assertEquals(p1.getId(), players.findByNickname(p1.getNickname()).orElseThrow().getId());
        assertTrue(players.findByPlayerType("PRO").stream().anyMatch(p -> p.getId().equals(p1.getId())));
        assertTrue(players.findAll().stream().anyMatch(p -> p.getId().equals(p1.getId())));
        p1.setNickname("updated-" + suffix); players.update(p1);
        assertTrue(players.findByNickname("pro-" + suffix).isEmpty());

        Team team1 = new Team(null, "team1-" + suffix, "EU"); team1.addPlayer(p1); team1.addPlayer(p2); team1.addPlayer(p3); teams.save(team1);
        Team team2 = new Team(null, "team2-" + suffix, "NA"); team2.addPlayer(p1); team2.addPlayer(p2); team2.addPlayer(p3); teams.save(team2);
        assertEquals(3, teams.findById(team1.getId()).orElseThrow().getPlayers().size());
        assertEquals(team1.getId(), teams.findByName(team1.getName()).orElseThrow().getId());
        assertEquals(1, teams.findByRegion("EU").stream().filter(t -> t.getId().equals(team1.getId())).count());
        assertTrue(teams.findAll().stream().anyMatch(t -> t.getId().equals(team1.getId())));

        Tournament tournament = new OnlineTournament(null, "cup-" + suffix, LocalDate.now(), LocalDate.now().plusDays(1), BigDecimal.TEN, 8, "https://example.test", "EU");
        tournament.setStatus(TournamentStatus.REGISTRATION_OPEN); tournament.registerTeam(team1); tournament.registerTeam(team2); tournaments.save(tournament);
        assertEquals(2, tournaments.findById(tournament.getId()).orElseThrow().getRegisteredTeams().size());
        assertEquals(tournament.getId(), tournaments.findByName(tournament.getName()).orElseThrow().getId());
        assertTrue(tournaments.findByStatus(TournamentStatus.REGISTRATION_OPEN).stream().anyMatch(t -> t.getId().equals(tournament.getId())));
        assertTrue(tournaments.findAll().stream().anyMatch(t -> t.getId().equals(tournament.getId())));

        Group group = new Group(null, "group-" + suffix, tournament); group.addTeam(team1); group.addTeam(team2); groups.save(group);
        assertEquals(tournament.getId(), groups.findByTournamentId(tournament.getId()).stream().filter(g -> g.getId().equals(group.getId())).findFirst().orElseThrow().getTournament().getId());
        assertTrue(groups.findAll().stream().anyMatch(g -> g.getId().equals(group.getId())));
        Match match = new Match(null, team1, team2, LocalDateTime.now().withNano(0), "Final"); match.setGroup(group); match.setResult(2, 1); matches.save(match);
        assertEquals(MatchStatus.COMPLETED, matches.findByStatus(MatchStatus.COMPLETED).stream().filter(m -> m.getId().equals(match.getId())).findFirst().orElseThrow().getStatus());
        assertTrue(matches.findByGroupId(group.getId()).stream().anyMatch(m -> m.getId().equals(match.getId())));
        assertTrue(matches.findAll().stream().anyMatch(m -> m.getId().equals(match.getId())));
        assertTrue(groups.findById(group.getId()).orElseThrow().getMatches().stream().anyMatch(m -> m.getId().equals(match.getId())));

        match.setTeam1Score(3); match.setTeam2Score(0); matches.update(match); assertEquals(3, matches.findById(match.getId()).orElseThrow().getTeam1Score());
        match.setTeam1(null); match.setTeam2(null); match.setGroup(null); matches.delete(match.getId());
        group.getMatches().clear(); group.setTournament(null); group.getTeams().clear(); groups.delete(group.getId());
        tournament.getRegisteredTeams().clear(); tournaments.delete(tournament.getId());
        team1.getPlayers().clear(); team2.getPlayers().clear(); teams.delete(team1.getId()); teams.delete(team2.getId());
        players.delete(p1.getId()); players.delete(p2.getId()); players.delete(p3.getId());
        assertTrue(players.findById(p1.getId()).isEmpty());
    }
}
