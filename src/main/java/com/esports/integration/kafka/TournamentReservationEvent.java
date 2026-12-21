package com.esports.integration.kafka;

/** JSON contract published when a team reserves a place in a tournament. */
public record TournamentReservationEvent(
        String eventId,
        String eventType,
        Long tournamentId,
        String tournamentName,
        Long teamId,
        String teamName,
        String organizerName,
        String occurredAt) {
}
