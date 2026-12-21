package com.esports.infrastructure.cassandra.mapper;

import com.esports.domain.model.Team;
import java.util.List;

/** Maps a team and its player references; player documents remain in their own tables. */
public final class CassandraTeamMapper {
    private CassandraTeamMapper() { }
    public static String toPayload(Team team) {
        List<Long> players = team.getPlayers() == null ? List.of() : team.getPlayers().stream().map(p -> p.getId()).toList();
        return CassandraJson.write(new TeamRow(team.getId(), team.getName(), team.getRegion(), players));
    }
    public static TeamRow fromPayload(String payload) { return CassandraJson.read(payload, TeamRow.class); }
    public static Team toDomain(TeamRow row) { return new Team(row.id(), row.name(), row.region()); }
    public record TeamRow(Long id, String name, String region, List<Long> playerIds) { }
}
