package com.esports.infrastructure.redis;

/** Signals that Redis cannot currently serve a cache operation. */
public class RedisUnavailableException extends RuntimeException {
    public RedisUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
