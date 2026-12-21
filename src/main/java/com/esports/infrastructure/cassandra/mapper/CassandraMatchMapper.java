package com.esports.infrastructure.cassandra.mapper;

import com.esports.domain.model.Match;
import com.esports.domain.model.MatchStatus;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** Maps a match and its references to teams and group by identifier. */
public final class CassandraMatchMapper {
    private CassandraMatchMapper() { }
    public static String toPayload(Match match) {
        return CassandraJson.write(new MatchRow(match.getId(), id(match.getTeam1()), id(match.getTeam2()), match.getTeam1Score(), match.getTeam2Score(), match.getMatchDate() == null ? null : match.getMatchDate().toInstant(ZoneOffset.UTC).toString(), match.getStatus() == null ? null : match.getStatus().name(), match.getGroup() == null ? null : match.getGroup().getId(), match.getRound()));
    }
    public static MatchRow fromPayload(String payload) { return CassandraJson.read(payload, MatchRow.class); }
    public static Match toDomain(MatchRow row) {
        Match match = new Match();
        match.setId(row.id()); match.setTeam1Score(row.team1Score()); match.setTeam2Score(row.team2Score());
        match.setMatchDate(row.matchDate() == null ? null : java.time.Instant.parse(row.matchDate()).atZone(ZoneOffset.UTC).toLocalDateTime());
        match.setStatus(row.status() == null ? null : MatchStatus.valueOf(row.status())); match.setRound(row.round());
        return match;
    }
    private static Long id(com.esports.domain.model.Team team) { return team == null ? null : team.getId(); }
    public record MatchRow(Long id, Long team1Id, Long team2Id, Integer team1Score, Integer team2Score, String matchDate, String status, Long groupId, String round) { }
}
