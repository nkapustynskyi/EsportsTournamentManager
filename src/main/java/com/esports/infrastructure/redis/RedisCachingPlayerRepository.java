package com.esports.infrastructure.redis;

import com.esports.domain.model.Player;
import com.esports.domain.repository.PlayerRepository;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Decorator adding a Redis cache to the MongoDB-backed PlayerRepository. */
public final class RedisCachingPlayerRepository implements PlayerRepository {
    private final PlayerRepository mongoRepository;
    private final RedisPlayerCache cache;

    public RedisCachingPlayerRepository(PlayerRepository mongoRepository, RedisPlayerCache cache) {
        this.mongoRepository = Objects.requireNonNull(mongoRepository);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public void save(Player player) {
        mongoRepository.save(player);
        invalidateSafely(player.getId());
    }

    @Override
    public void update(Player player) {
        mongoRepository.update(player);
        invalidateSafely(player.getId());
    }

    @Override
    public void delete(Long id) {
        mongoRepository.delete(id);
        invalidateSafely(id);
    }

    @Override
    public Optional<Player> findById(Long id) {
        if (id == null) return mongoRepository.findById(null);

        try {
            Optional<Player> cached = cache.get(id);
            if (cached.isPresent()) return cached;
         } catch (RedisUnavailableException ignored) {
            // Redis is an optional acceleration layer. Continue with MongoDB.
        }

        Optional<Player> fromMongo = mongoRepository.findById(id);
        fromMongo.ifPresent(this::cacheSafely);
        return fromMongo;
    }

    @Override
    public List<Player> findAll() {
        return mongoRepository.findAll();
    }

    @Override
    public Optional<Player> findByNickname(String nickname) {
        return mongoRepository.findByNickname(nickname);
    }

    @Override
    public List<Player> findByPlayerType(String playerType) {
        return mongoRepository.findByPlayerType(playerType);
    }

    /** Public invalidation hook for explicit cache refresh workflows and benchmarks. */
    public void invalidate(Long playerId) {
        invalidateSafely(playerId);
    }

    private void cacheSafely(Player player) {
        try {
            cache.put(player);
        } catch (RedisUnavailableException ignored) {
            // Return the MongoDB result even when it cannot be cached.
        }
    }

    private void invalidateSafely(Long playerId) {
        try {
            cache.invalidate(playerId);
        } catch (RedisUnavailableException ignored) {
            // MongoDB has already completed the write; TTL bounds stale cache lifetime.
        }
    }
}
