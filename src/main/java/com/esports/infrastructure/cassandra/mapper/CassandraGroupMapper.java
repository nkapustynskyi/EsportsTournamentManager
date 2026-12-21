package com.esports.infrastructure.cassandra.mapper;

import com.esports.domain.model.Group;
import com.esports.domain.model.Team;
import java.util.List;

/** Maps a group with its tournament, team, and match identifiers. */
public final class CassandraGroupMapper {
    private CassandraGroupMapper() { }
    public static String toPayload(Group group) {
        List<Long> teamIds = group.getTeams() == null ? List.of() : group.getTeams().stream().map(Team::getId).toList();
        Long tournamentId = group.getTournament() == null ? null : group.getTournament().getId();
        return CassandraJson.write(new GroupRow(group.getId(), group.getName(), tournamentId, teamIds));
    }
    public static GroupRow fromPayload(String payload) { return CassandraJson.read(payload, GroupRow.class); }
    public static Group toDomain(GroupRow row) { return new Group(row.id(), row.name(), null); }
    public record GroupRow(Long id, String name, Long tournamentId, List<Long> teamIds) { }
}
