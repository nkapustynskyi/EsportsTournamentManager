package com.esports.infrastructure.redis;

import com.esports.domain.model.Player;
import com.esports.domain.model.ProPlayer;
import com.esports.domain.repository.PlayerRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RedisCachingPlayerRepositoryTest {
    @Test
    void cacheHitAvoidsMongoReadAndUpdateInvalidatesCachedPlayer() {
        InMemoryRedisStore store = new InMemoryRedisStore();
        RedisPlayerCache cache = new RedisPlayerCache(store, 300);
        FakePlayerRepository mongo = new FakePlayerRepository();
        Player original = new ProPlayer(1L, "before", "AWPer", BigDecimal.TEN, "Sponsor");
        mongo.save(original);
        RedisCachingPlayerRepository repository = new RedisCachingPlayerRepository(mongo, cache);

        assertEquals("before", repository.findById(1L).orElseThrow().getNickname());
        int readsAfterMiss = mongo.findByIdCalls;
        assertEquals("before", repository.findById(1L).orElseThrow().getNickname());
        assertEquals(readsAfterMiss, mongo.findByIdCalls, "second read should come from Redis");

        Player updated = new ProPlayer(1L, "after", "AWPer", BigDecimal.TEN, "Sponsor");
        repository.update(updated);

        assertEquals("after", repository.findById(1L).orElseThrow().getNickname());
        assertEquals(readsAfterMiss + 1, mongo.findByIdCalls,
                "read after invalidation should load the updated MongoDB record");
    }

    @Test
    void fallsBackToMongoWhenRedisIsUnavailable() {
        Player player = new ProPlayer(9L, "mongo-source", "Rifler", BigDecimal.ONE, "Sponsor");
        FakePlayerRepository mongo = new FakePlayerRepository();
        mongo.save(player);
        RedisKeyValueStore unavailableStore = new RedisKeyValueStore() {
            @Override
            public String get(String key) {
                throw new RedisUnavailableException("Redis down", null);
            }

            @Override
            public void setWithExpiry(String key, String value, long ttlSeconds) {
                throw new RedisUnavailableException("Redis down", null);
            }

            @Override
            public void delete(String key) {
                throw new RedisUnavailableException("Redis down", null);
            }
        };
        RedisCachingPlayerRepository repository = new RedisCachingPlayerRepository(
                mongo, new RedisPlayerCache(unavailableStore, 300));

        assertEquals("mongo-source", repository.findById(9L).orElseThrow().getNickname());
        assertEquals(1, mongo.findByIdCalls);
    }

    private static final class InMemoryRedisStore implements RedisKeyValueStore {
        private final Map<String, String> values = new HashMap<>();

        @Override
        public String get(String key) {
            return values.get(key);
        }

        @Override
        public void setWithExpiry(String key, String value, long ttlSeconds) {
            values.put(key, value);
        }

        @Override
        public void delete(String key) {
            values.remove(key);
        }
    }

    private static final class FakePlayerRepository implements PlayerRepository {
        private final Map<Long, Player> players = new HashMap<>();
        private long nextId = 1;
        private int findByIdCalls;

        @Override
        public void save(Player player) {
            if (player.getId() == null) player.setId(nextId++);
            players.put(player.getId(), player);
        }

        @Override
        public void update(Player player) {
            players.put(player.getId(), player);
        }

        @Override
        public void delete(Long id) {
            players.remove(id);
        }

        @Override
        public Optional<Player> findById(Long id) {
            findByIdCalls++;
            return Optional.ofNullable(players.get(id));
        }

        @Override
        public List<Player> findAll() {
            return List.copyOf(players.values());
        }

        @Override
        public Optional<Player> findByNickname(String nickname) {
            return players.values().stream().filter(player -> player.getNickname().equals(nickname)).findFirst();
        }

        @Override
        public List<Player> findByPlayerType(String playerType) {
            return players.values().stream().filter(player -> player.getPlayerType().equals(playerType)).toList();
        }
    }
}
