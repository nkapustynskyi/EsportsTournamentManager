package com.esports.infrastructure.kafka;

import com.esports.domain.model.OnlineTournament;
import com.esports.domain.model.Team;
import com.esports.domain.model.Tournament;
import com.esports.domain.model.TournamentStatus;
import com.esports.domain.repository.TournamentRepository;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KafkaPublishingTournamentRepositoryTest {
    @Test
    void updatePublishesOnlyNewlyRegisteredTeamsAfterSaving() {
        OnlineTournament stored = tournament();
        Team existing = team(1L, "Existing");
        stored.getRegisteredTeams().add(existing);
        FakeRepository repository = new FakeRepository(stored);
        List<Long> publishedTeamIds = new ArrayList<>();
        KafkaReservationPublisher publisher = (tournament, team) -> {
            assertEquals(2, repository.updateCount, "Mongo-backed delegate must be updated before publishing");
            publishedTeamIds.add(team.getId());
            return new RecordMetadata(new TopicPartition("esports.tournament-reservations", 0), 0L, 0, 0L, 0, 0);
        };

        OnlineTournament updated = tournament();
        updated.getRegisteredTeams().add(existing);
        updated.getRegisteredTeams().add(team(2L, "New team"));
        repository.updateCount = 1;

        new KafkaPublishingTournamentRepository(repository, publisher).update(updated);

        assertEquals(List.of(2L), publishedTeamIds);
        assertEquals(2, repository.updateCount);
    }

    private static OnlineTournament tournament() {
        OnlineTournament tournament = new OnlineTournament(5L, "Test Cup", LocalDate.now(),
                LocalDate.now().plusDays(1), BigDecimal.TEN, 8, "https://example.test", "EU");
        tournament.setStatus(TournamentStatus.UPCOMING);
        return tournament;
    }

    private static Team team(long id, String name) {
        return new Team(id, name, "EU");
    }

    private static final class FakeRepository implements TournamentRepository {
        private Tournament current;
        private int updateCount;
        private FakeRepository(Tournament current) { this.current = current; }
        @Override public void save(Tournament tournament) { current = tournament; }
        @Override public void update(Tournament tournament) { current = tournament; updateCount++; }
        @Override public void delete(Long id) { }
        @Override public Optional<Tournament> findById(Long id) { return Optional.ofNullable(current); }
        @Override public List<Tournament> findAll() { return current == null ? List.of() : List.of(current); }
        @Override public List<Tournament> findByStatus(TournamentStatus status) { return List.of(); }
        @Override public Optional<Tournament> findByName(String name) { return Optional.empty(); }
    }
}
