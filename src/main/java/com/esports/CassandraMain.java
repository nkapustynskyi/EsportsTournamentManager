package com.esports;

import com.esports.domain.repository.*;
import com.esports.infrastructure.cassandra.CassandraDatabaseProvider;
import com.esports.infrastructure.cassandra.adapter.*;

/** Small Cassandra entry point that initializes schema and exercises repository reads. */
public final class CassandraMain {
    private CassandraMain() { }
    public static void main(String[] args) {
        try {
            CassandraDatabaseProvider.getSession();
            PlayerRepository players = new CassandraPlayerRepositoryAdapter();
            TeamRepository teams = new CassandraTeamRepositoryAdapter();
            TournamentRepository tournaments = new CassandraTournamentRepositoryAdapter();
            GroupRepository groups = new CassandraGroupRepositoryAdapter();
            MatchRepository matches = new CassandraMatchRepositoryAdapter();
            System.out.printf("Cassandra is ready. Players=%d, teams=%d, tournaments=%d, groups=%d, matches=%d%n",
                    players.findAll().size(), teams.findAll().size(), tournaments.findAll().size(),
                    groups.findAll().size(), matches.findAll().size());
        } finally {
            CassandraDatabaseProvider.close();
        }
    }
}
