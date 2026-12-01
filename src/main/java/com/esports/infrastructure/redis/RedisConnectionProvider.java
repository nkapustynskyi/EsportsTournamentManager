package com.esports.infrastructure.redis;

import redis.clients.jedis.RedisClient;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Loads Redis connection settings from redis.properties, with environment overrides. */
public final class RedisConnectionProvider {
    private static final Properties SETTINGS = loadSettings();

    private RedisConnectionProvider() {
    }

    public static RedisKeyValueStore createStore() {
        return new JedisRedisKeyValueStore(ClientHolder.CLIENT);
    }

    public static void close() {
        ClientHolder.CLIENT.close();
    }

    public static String redisUri() {
        return System.getProperty("redis.uri",
                System.getenv().getOrDefault("REDIS_URI", SETTINGS.getProperty("redis.uri")));
    }

    public static long playerCacheTtlSeconds() {
        String configured = System.getProperty("redis.player.ttl.seconds",
                System.getenv().getOrDefault("REDIS_PLAYER_TTL_SECONDS",
                        SETTINGS.getProperty("redis.player.ttl.seconds", "300")));
        long ttl = Long.parseLong(configured);
        if (ttl <= 0) {
            throw new IllegalArgumentException("Redis player cache TTL must be positive");
        }
        return ttl;
    }

    private static Properties loadSettings() {
        Properties properties = new Properties();
        try (InputStream input = RedisConnectionProvider.class.getClassLoader()
                .getResourceAsStream("redis.properties")) {
            if (input == null) {
                throw new IllegalStateException("redis.properties was not found on the classpath");
            }
            properties.load(input);
            return properties;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load redis.properties", exception);
        }
    }

    private static final class ClientHolder {
        private static final RedisClient CLIENT = RedisClient.create(redisUri());
    }
}
