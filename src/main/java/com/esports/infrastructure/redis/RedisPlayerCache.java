package com.esports.infrastructure.redis;

import com.esports.domain.model.Player;
import com.esports.infrastructure.mongodb.document.PlayerDocument;
import com.esports.infrastructure.mongodb.mapper.PlayerMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Objects;
import java.util.Optional;

/** Cache-aside storage for player documents, addressed by domain ID. */
public final class RedisPlayerCache {
    private static final String KEY_PREFIX = "esports:player:id:";

    private final RedisKeyValueStore store;
    private final ObjectMapper objectMapper;
    private final long ttlSeconds;

    public RedisPlayerCache(RedisKeyValueStore store, long ttlSeconds) {
        this(store, ttlSeconds, new ObjectMapper());
    }

    RedisPlayerCache(RedisKeyValueStore store, long ttlSeconds, ObjectMapper objectMapper) {
        this.store = Objects.requireNonNull(store);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        if (ttlSeconds <= 0) {
            throw new IllegalArgumentException("Cache TTL must be positive");
        }
        this.ttlSeconds = ttlSeconds;
    }

    public Optional<Player> get(Long playerId) {
        if (playerId == null) return Optional.empty();
        String json = store.get(key(playerId));
        if (json == null) return Optional.empty();
        try {
            PlayerDocument document = objectMapper.readValue(json, PlayerDocument.class);
            return Optional.ofNullable(PlayerMapper.toDomain(document));
        } catch (JsonProcessingException exception) {
            store.delete(key(playerId));
            return Optional.empty();
        }
    }

    public void put(Player player) {
        if (player == null || player.getId() == null) return;
        try {
            String json = objectMapper.writeValueAsString(PlayerMapper.toDocument(player));
            store.setWithExpiry(key(player.getId()), json, ttlSeconds);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize player for Redis cache", exception);
        }
    }

    public void invalidate(Long playerId) {
        if (playerId != null) store.delete(key(playerId));
    }

    public long ttlSeconds() {
        return ttlSeconds;
    }

    public String keyFor(Long playerId) {
        return key(playerId);
    }

    private static String key(Long playerId) {
        return KEY_PREFIX + playerId;
    }
}
