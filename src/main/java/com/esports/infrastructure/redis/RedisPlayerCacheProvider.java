package com.esports.infrastructure.redis;

/** Creates the configured player cache. */
public final class RedisPlayerCacheProvider {
    private RedisPlayerCacheProvider() {
    }

    public static RedisPlayerCache create() {
        return new RedisPlayerCache(RedisConnectionProvider.createStore(),
                RedisConnectionProvider.playerCacheTtlSeconds());
    }
}
