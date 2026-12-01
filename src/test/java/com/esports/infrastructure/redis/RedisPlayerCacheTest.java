package com.esports.infrastructure.redis;

import com.esports.domain.model.AmateurPlayer;
import com.esports.domain.model.Player;
import com.esports.domain.model.ProPlayer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RedisPlayerCacheTest {
    @Test
    void writesPlayerWithTtlAndReadsBackConcreteDomainType() {
        InMemoryRedisStore store = new InMemoryRedisStore();
        RedisPlayerCache cache = new RedisPlayerCache(store, 300);
        Player player = new ProPlayer(42L, "cache-awper", "AWPer",
                new BigDecimal("5000.00"), "Sponsor");

        cache.put(player);

        assertEquals(300, store.ttlSeconds.get(cache.keyFor(42L)));
        Player cached = cache.get(42L).orElseThrow();
        assertInstanceOf(ProPlayer.class, cached);
        assertEquals(player.getNickname(), cached.getNickname());
        assertEquals(new BigDecimal("5000.00"), ((ProPlayer) cached).getSalary());
        assertEquals("Sponsor", ((ProPlayer) cached).getSponsor());
    }

    @Test
    void supportsAmateurPlayerAndInvalidatesItsCacheEntry() {
        InMemoryRedisStore store = new InMemoryRedisStore();
        RedisPlayerCache cache = new RedisPlayerCache(store, 300);
        Player player = new AmateurPlayer(7L, "cache-amateur", "Support", "Global Elite", 1200);

        cache.put(player);
        Optional<Player> cached = cache.get(7L);
        assertInstanceOf(AmateurPlayer.class, cached.orElseThrow());

        cache.invalidate(7L);

        assertTrue(cache.get(7L).isEmpty());
    }

    private static final class InMemoryRedisStore implements RedisKeyValueStore {
        private final Map<String, String> values = new HashMap<>();
        private final Map<String, Long> ttlSeconds = new HashMap<>();

        @Override
        public String get(String key) {
            return values.get(key);
        }

        @Override
        public void setWithExpiry(String key, String value, long ttl) {
            values.put(key, value);
            ttlSeconds.put(key, ttl);
        }

        @Override
        public void delete(String key) {
            values.remove(key);
            ttlSeconds.remove(key);
        }
    }
}
