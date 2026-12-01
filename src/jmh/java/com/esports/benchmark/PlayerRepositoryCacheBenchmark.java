package com.esports.benchmark;

import com.esports.domain.model.Player;
import com.esports.domain.model.ProPlayer;
import com.esports.infrastructure.mongodb.MongoDatabaseProvider;
import com.esports.infrastructure.mongodb.adapter.MongoPlayerRepositoryAdapter;
import com.esports.infrastructure.redis.RedisCachingPlayerRepository;
import com.esports.infrastructure.redis.RedisConnectionProvider;
import com.esports.infrastructure.redis.RedisKeyValueStore;
import com.esports.infrastructure.redis.RedisPlayerCache;
import com.esports.infrastructure.redis.RedisPlayerCacheProvider;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Threads;
import org.openjdk.jmh.annotations.Warmup;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Compares MongoDB reads, Redis hits, and Redis misses that load and fill from MongoDB. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
@Threads(1)
public class PlayerRepositoryCacheBenchmark {
    @Param({"mongo", "cache-hit", "cache-miss"})
    public String scenario;

    private MongoPlayerRepositoryAdapter mongoRepository;
    private RedisPlayerCache playerCache;
    private RedisCachingPlayerRepository cachedRepository;
    private Long playerId;

    @Setup(Level.Trial)
    public void setUp() {
        mongoRepository = new MongoPlayerRepositoryAdapter();
        RedisKeyValueStore redisStore = RedisConnectionProvider.createStore();
        redisStore.get("jmh:connection-check");
        playerCache = RedisPlayerCacheProvider.create();
        cachedRepository = new RedisCachingPlayerRepository(mongoRepository, playerCache);

        Player benchmarkPlayer = new ProPlayer(null,
                "jmh-player-" + UUID.randomUUID(), "AWPer", new BigDecimal("5000.00"), "JMH");
        mongoRepository.save(benchmarkPlayer);
        playerId = benchmarkPlayer.getId();
    }

    @Setup(Level.Invocation)
    public void prepareScenario() {
        if ("cache-miss".equals(scenario)) {
            cachedRepository.invalidate(playerId);
        } else if ("cache-hit".equals(scenario)) {
            mongoRepository.findById(playerId).ifPresent(playerCache::put);
        }
    }

    @Benchmark
    public Optional<Player> readPlayerById() {
        return switch (scenario) {
            case "mongo" -> mongoRepository.findById(playerId);
            case "cache-hit", "cache-miss" -> cachedRepository.findById(playerId);
            default -> throw new IllegalStateException("Unknown scenario: " + scenario);
        };
    }

    @TearDown(Level.Trial)
    public void tearDown() {
        if (playerId != null) {
            cachedRepository.invalidate(playerId);
            mongoRepository.delete(playerId);
        }
        RedisConnectionProvider.close();
        MongoDatabaseProvider.close();
    }
}
