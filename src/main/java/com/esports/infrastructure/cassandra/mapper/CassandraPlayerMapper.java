package com.esports.infrastructure.cassandra.mapper;

import com.esports.domain.model.AmateurPlayer;
import com.esports.domain.model.Player;
import com.esports.domain.model.ProPlayer;

import java.math.BigDecimal;

/** Converts polymorphic domain players to the flat row payload used by Cassandra tables. */
public final class CassandraPlayerMapper {
    private CassandraPlayerMapper() { }
    public static String toPayload(Player player) {
        if (player instanceof ProPlayer pro) return CassandraJson.write(new PlayerRow(player.getId(), "PRO", player.getNickname(), player.getRole(), pro.getSalary() == null ? null : pro.getSalary().toString(), pro.getSponsor(), null, null));
        if (player instanceof AmateurPlayer amateur) return CassandraJson.write(new PlayerRow(player.getId(), "AMATEUR", player.getNickname(), player.getRole(), null, null, amateur.getRank(), amateur.getHoursPlayed()));
        throw new IllegalArgumentException("Unsupported Player implementation: " + player.getClass().getName());
    }
    public static Player toDomain(String payload) {
        PlayerRow row = readRow(payload);
        return switch (row.type()) {
            case "PRO" -> new ProPlayer(row.id(), row.nickname(), row.role(), row.salary() == null ? null : new BigDecimal(row.salary()), row.sponsor());
            case "AMATEUR" -> new AmateurPlayer(row.id(), row.nickname(), row.role(), row.rank(), row.hoursPlayed());
            default -> throw new IllegalArgumentException("Unknown Cassandra player type: " + row.type());
        };
    }
    public static PlayerRow readRow(String payload) { return CassandraJson.read(payload, PlayerRow.class); }
    public record PlayerRow(Long id, String type, String nickname, String role, String salary, String sponsor, String rank, Integer hoursPlayed) { }
}
