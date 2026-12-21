package com.esports.infrastructure.kafka;

import com.esports.domain.model.Team;
import com.esports.domain.model.Tournament;
import com.esports.domain.model.TournamentStatus;
import com.esports.domain.repository.TournamentRepository;
import org.apache.kafka.clients.producer.RecordMetadata;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Repository decorator publishing events for newly persisted team reservations. */
public final class KafkaPublishingTournamentRepository implements TournamentRepository {
    private final TournamentRepository delegate;
    private final KafkaReservationPublisher producer;

    public KafkaPublishingTournamentRepository(TournamentRepository delegate, KafkaReservationPublisher producer) {
        this.delegate = delegate;
        this.producer = producer;
    }

    @Override public void save(Tournament tournament) {
        delegate.save(tournament);
        for (Team team : safeTeams(tournament)) logPublished(tournament, team);
    }

    @Override public void update(Tournament tournament) {
        Set<Long> previousTeamIds = delegate.findById(tournament.getId())
                .map(KafkaPublishingTournamentRepository::teamIds).orElseGet(Set::of);
        delegate.update(tournament);
        for (Team team : safeTeams(tournament)) {
            if (!previousTeamIds.contains(team.getId())) logPublished(tournament, team);
        }
    }

    @Override public void delete(Long id) { delegate.delete(id); }
    @Override public Optional<Tournament> findById(Long id) { return delegate.findById(id); }
    @Override public List<Tournament> findAll() { return delegate.findAll(); }
    @Override public List<Tournament> findByStatus(TournamentStatus status) { return delegate.findByStatus(status); }
    @Override public Optional<Tournament> findByName(String name) { return delegate.findByName(name); }

    private void logPublished(Tournament tournament, Team team) {
        RecordMetadata metadata = producer.publish(tournament, team);
        System.out.printf("Kafka reservation sent: topic=%s partition=%d offset=%d tournamentId=%d teamId=%d%n",
                metadata.topic(), metadata.partition(), metadata.offset(), tournament.getId(), team.getId());
    }

    private static Set<Long> teamIds(Tournament tournament) {
        Set<Long> ids = new HashSet<>();
        for (Team team : safeTeams(tournament)) ids.add(team.getId());
        return ids;
    }

    private static List<Team> safeTeams(Tournament tournament) {
        return tournament.getRegisteredTeams() == null ? List.of() : tournament.getRegisteredTeams();
    }
}
