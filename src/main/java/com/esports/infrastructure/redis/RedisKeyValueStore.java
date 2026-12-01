package com.esports.infrastructure.redis;

/** Small Redis command boundary that keeps cache behavior independently testable. */
public interface RedisKeyValueStore {
    String get(String key);
    void setWithExpiry(String key, String value, long ttlSeconds);
    void delete(String key);
}
