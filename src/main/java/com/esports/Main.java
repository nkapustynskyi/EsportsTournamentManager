package com.esports;

import com.esports.domain.model.Player;
import com.esports.domain.model.Team;
import com.esports.domain.model.Tournament;
import com.esports.domain.model.OnlineTournament;
import com.esports.domain.repository.PlayerRepository;
import com.esports.domain.repository.TeamRepository;
import com.esports.domain.repository.TournamentRepository;
import com.esports.infrastructure.kafka.KafkaPublishingTournamentRepository;
import com.esports.infrastructure.kafka.KafkaReservationProducer;
import com.esports.infrastructure.mongodb.MongoDatabaseProvider;
import com.esports.infrastructure.mongodb.adapter.MongoPlayerRepositoryAdapter;
import com.esports.infrastructure.mongodb.adapter.MongoTeamRepositoryAdapter;
import com.esports.infrastructure.mongodb.adapter.MongoTournamentRepositoryAdapter;
import com.esports.infrastructure.redis.RedisCachingPlayerRepository;
import com.esports.infrastructure.redis.RedisConnectionProvider;
import com.esports.infrastructure.redis.RedisPlayerCacheProvider;

import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Application entry point for the MongoDB implementation. */
public class Main {
    public static void main(String[] args) {
        KafkaReservationProducer reservationProducer = null;
        try {
            System.out.println("=== Esports Tournament Manager (MongoDB + Redis + Kafka) ===\n");
            PlayerRepository playerRepository = new RedisCachingPlayerRepository(
                    new MongoPlayerRepositoryAdapter(), RedisPlayerCacheProvider.create());
            TeamRepository teamRepository = new MongoTeamRepositoryAdapter(
                    MongoDatabaseProvider.getDatabase(), playerRepository);
            reservationProducer = new KafkaReservationProducer();
            TournamentRepository tournamentRepository = new KafkaPublishingTournamentRepository(
                    new MongoTournamentRepositoryAdapter(), reservationProducer);

            if (args.length == 1 && "--demo-reservation".equals(args[0])) {
                createDemoReservation(playerRepository, teamRepository, tournamentRepository);
                return;
            }
            if (args.length == 3 && "--reserve".equals(args[0])) {
                registerTeam(Long.parseLong(args[1]), Long.parseLong(args[2]), teamRepository, tournamentRepository);
                return;
            }

            List<Team> teams = teamRepository.findAll();
            System.out.println("Teams:");
            for (Team team : teams) {
                System.out.printf("- %s (%s), %d players%n", team.getName(), team.getRegion(),
                        team.getPlayers().size());
                for (Player player : team.getPlayers()) {
                    System.out.printf("  - %s [%s, %s]%n", player.getNickname(),
                            player.getPlayerType(), player.getRole());
                }
            }

            List<Tournament> tournaments = tournamentRepository.findAll();
            System.out.println("\nTournaments:");
            for (Tournament tournament : tournaments) {
                System.out.printf("- %s [%s, %s], %d registered teams%n",
                        tournament.getName(), tournament.getTournamentType(), tournament.getStatus(),
                        tournament.getRegisteredTeams().size());
            }
        } catch (Exception e) {
            System.err.println("MongoDB application failed: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (reservationProducer != null) reservationProducer.close();
            RedisConnectionProvider.close();
            MongoDatabaseProvider.close();
        }
    }

    private static void createDemoReservation(PlayerRepository players, TeamRepository teams,
                                              TournamentRepository tournaments) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Player player1 = new com.esports.domain.model.ProPlayer(null, "demo-pro-" + suffix, "AWPer", new BigDecimal("2500"), "Demo Sponsor");
        Player player2 = new com.esports.domain.model.AmateurPlayer(null, "demo-am1-" + suffix, "Rifler", "Gold", 40);
        Player player3 = new com.esports.domain.model.AmateurPlayer(null, "demo-am2-" + suffix, "Support", "Platinum", 60);
        players.save(player1); players.save(player2); players.save(player3);

        Team team = new Team(null, "Demo Team " + suffix, "EU");
        team.addPlayer(player1); team.addPlayer(player2); team.addPlayer(player3);
        teams.save(team);

        Tournament tournament = new OnlineTournament(null, "Demo Cup " + suffix, LocalDate.now(),
                LocalDate.now().plusDays(2), new BigDecimal("1000"), 8,
                "https://example.com/demo", "EU");
        tournaments.save(tournament);
        tournament.registerTeam(team);
        tournaments.update(tournament);
        System.out.printf("Created tournament reservation: tournamentId=%d teamId=%d%n",
                tournament.getId(), team.getId());
    }

    private static void registerTeam(Long tournamentId, Long teamId, TeamRepository teams,
                                     TournamentRepository tournaments) {
        Tournament tournament = tournaments.findById(tournamentId)
                .orElseThrow(() -> new IllegalArgumentException("Tournament not found: " + tournamentId));
        Team team = teams.findById(teamId)
                .orElseThrow(() -> new IllegalArgumentException("Team not found: " + teamId));
        tournament.registerTeam(team);
        tournaments.update(tournament);
    }
}
