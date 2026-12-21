package com.esports.infrastructure.cassandra.mapper;

import com.esports.domain.model.LanTournament;
import com.esports.domain.model.OnlineTournament;
import com.esports.domain.model.Team;
import com.esports.domain.model.Tournament;
import com.esports.domain.model.TournamentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Maps tournament fields and denormalized team identifiers to a query row. */
public final class CassandraTournamentMapper {
    private CassandraTournamentMapper() { }
    public static String toPayload(Tournament t) {
        List<Long> teams = t.getRegisteredTeams() == null ? List.of() : t.getRegisteredTeams().stream().map(Team::getId).toList();
        String stream = t instanceof OnlineTournament o ? o.getStreamUrl() : null;
        String server = t instanceof OnlineTournament o ? o.getServerLocation() : null;
        String venue = t instanceof LanTournament l ? l.getVenue() : null;
        String city = t instanceof LanTournament l ? l.getCity() : null;
        return CassandraJson.write(new TournamentRow(t.getId(), t.getTournamentType(), t.getName(), t.getStartDate() == null ? null : t.getStartDate().toString(), t.getEndDate() == null ? null : t.getEndDate().toString(), t.getPrizePool() == null ? null : t.getPrizePool().toString(), t.getStatus() == null ? null : t.getStatus().name(), t.getMaxTeams(), teams, stream, server, venue, city));
    }
    public static TournamentRow fromPayload(String payload) { return CassandraJson.read(payload, TournamentRow.class); }
    public static Tournament toDomain(TournamentRow r) {
        Tournament t = switch (r.type()) {
            case "ONLINE" -> new OnlineTournament(r.id(), r.name(), date(r.startDate()), date(r.endDate()), decimal(r.prizePool()), r.maxTeams(), r.streamUrl(), r.serverLocation());
            case "LAN" -> new LanTournament(r.id(), r.name(), date(r.startDate()), date(r.endDate()), decimal(r.prizePool()), r.maxTeams(), r.venue(), r.city());
            default -> throw new IllegalArgumentException("Unknown tournament type: " + r.type());
        };
        t.setStatus(r.status() == null ? null : TournamentStatus.valueOf(r.status()));
        return t;
    }
    private static LocalDate date(String s) { return s == null ? null : LocalDate.parse(s); }
    private static BigDecimal decimal(String s) { return s == null ? null : new BigDecimal(s); }
    public record TournamentRow(Long id, String type, String name, String startDate, String endDate, String prizePool, String status, Integer maxTeams, List<Long> registeredTeamIds, String streamUrl, String serverLocation, String venue, String city) { }
}
