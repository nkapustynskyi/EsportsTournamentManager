package com.esports.infrastructure.redis;

import redis.clients.jedis.RedisClient;
import redis.clients.jedis.exceptions.JedisConnectionException;

import java.util.Objects;

/** Jedis-backed implementation of the cache command boundary. */
public final class JedisRedisKeyValueStore implements RedisKeyValueStore {
    private final RedisClient client;

    public JedisRedisKeyValueStore(RedisClient client) {
        this.client = Objects.requireNonNull(client);
    }

    @Override
    public String get(String key) {
        try {
            return client.get(key);
        } catch (JedisConnectionException exception) {
            throw new RedisUnavailableException("Redis read failed", exception);
        }
    }

    @Override
    public void setWithExpiry(String key, String value, long ttlSeconds) {
        try {
            client.setex(key, ttlSeconds, value);
        } catch (JedisConnectionException exception) {
            throw new RedisUnavailableException("Redis write failed", exception);
        }
    }

    @Override
    public void delete(String key) {
        try {
            client.del(key);
        } catch (JedisConnectionException exception) {
            throw new RedisUnavailableException("Redis invalidation failed", exception);
        }
    }
}
