package com.varellion.store.security.filter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Caffeine-backed {@link RateLimitStore} using isolated, bounded per-bucket caches.
 * <p>
 * Each bucket pairs a primary Window TinyLFU {@code cache} with a dedicated bounded
 * {@code blockedCache} for keys that have already exceeded their quota. Cold 1-hit bot
 * floods cannot enter {@code blockedCache} or evict active blocked attackers even during
 * cold-start cache warm-up.
 */
@Component
public class CaffeineRateLimitStore implements RateLimitStore {

    public static final long DEFAULT_MAX_ENTRIES = 50_000L;
    public static final long DEFAULT_BLOCKED_MAX_ENTRIES = 10_000L;
    public static final long DEFAULT_TTL_BUFFER_MS = 60_000L;

    private final ConcurrentMap<String, BucketHolder> buckets = new ConcurrentHashMap<>();

    @Override
    public void registerBucket(String bucketName, long maxEntries, long expireAfterWriteMs) {
        Objects.requireNonNull(bucketName, "bucketName must not be null");
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        if (expireAfterWriteMs <= 0) {
            throw new IllegalArgumentException("expireAfterWriteMs must be positive");
        }

        buckets.computeIfAbsent(bucketName, name -> createBucketHolder(maxEntries, expireAfterWriteMs));
    }

    @Override
    public RateLimitDecision consume(String bucketName, String key, int limit, long windowMs, long nowMs) {
        Objects.requireNonNull(bucketName, "bucketName must not be null");
        Objects.requireNonNull(key, "key must not be null");

        BucketHolder holder = buckets.computeIfAbsent(
                bucketName,
                name -> createBucketHolder(DEFAULT_MAX_ENTRIES, windowMs + DEFAULT_TTL_BUFFER_MS)
        );

        WindowCounter blockedCounter = holder.blockedCache.getIfPresent(key);
        if (blockedCounter != null) {
            RateLimitDecision blockedDecision = blockedCounter.incrementAndCheck(nowMs, windowMs, limit);
            if (!blockedDecision.windowRolledOver() && !blockedDecision.allowed()) {
                return blockedDecision;
            }
            // Window rolled over: move active counter back to primary cache before invalidating blockedCache
            holder.cache.put(key, blockedCounter);
            holder.blockedCache.invalidate(key);
            if (!blockedDecision.allowed()) {
                holder.blockedCache.put(key, blockedCounter);
            }
            return blockedDecision;
        }

        WindowCounter counter = holder.cache.get(key, k -> new WindowCounter(nowMs));
        RateLimitDecision decision = counter.incrementAndCheck(nowMs, windowMs, limit);
        if (decision.windowRolledOver()) {
            // Refresh Caffeine's expireAfterWrite clock on window rollover so active keys stay tracked.
            holder.cache.put(key, counter);
        }
        if (!decision.allowed()) {
            holder.blockedCache.put(key, counter);
        }
        return decision;
    }

    @Override
    public Map<String, BucketStats> getStats() {
        Map<String, BucketStats> result = new LinkedHashMap<>();
        buckets.forEach((name, holder) -> {
            CacheStats primaryStats = holder.cache.stats();
            CacheStats blockedStats = holder.blockedCache.stats();
            long hits = primaryStats.hitCount() + blockedStats.hitCount();
            long misses = primaryStats.missCount() + blockedStats.missCount();
            long requests = hits + misses;
            double hitRate = requests == 0L ? 1.0 : (double) hits / requests;

            result.put(name, new BucketStats(
                    holder.cache.estimatedSize(),
                    holder.maxEntries,
                    hits,
                    misses,
                    primaryStats.evictionCount() + blockedStats.evictionCount(),
                    hitRate
            ));
        });
        return Collections.unmodifiableMap(result);
    }

    /**
     * Triggers pending Caffeine maintenance (eviction/size accounting) across all buckets.
     * Primarily intended for deterministic verification in tests.
     */
    public void cleanUp() {
        buckets.values().forEach(holder -> {
            holder.cache.cleanUp();
            holder.blockedCache.cleanUp();
        });
    }

    private BucketHolder createBucketHolder(long maxEntries, long expireAfterWriteMs) {
        Duration ttl = Duration.ofMillis(expireAfterWriteMs);
        Cache<String, WindowCounter> cache = Caffeine.newBuilder()
                .maximumSize(maxEntries)
                .expireAfterWrite(ttl)
                .recordStats()
                .build();
        Cache<String, WindowCounter> blockedCache = Caffeine.newBuilder()
                .maximumSize(Math.min(maxEntries, DEFAULT_BLOCKED_MAX_ENTRIES))
                .expireAfterWrite(ttl)
                .recordStats()
                .build();
        return new BucketHolder(maxEntries, cache, blockedCache);
    }

    private record BucketHolder(
            long maxEntries,
            Cache<String, WindowCounter> cache,
            Cache<String, WindowCounter> blockedCache) {
    }

    /**
     * Thread-safe fixed-window request counter stored per key inside Caffeine.
     */
    public static final class WindowCounter {
        private long windowStartMs;
        private int count;

        public WindowCounter(long nowMs) {
            this.windowStartMs = nowMs;
            this.count = 0;
        }

        public synchronized RateLimitDecision incrementAndCheck(long now, long windowMs, int limit) {
            boolean windowRolledOver = false;
            if (now - windowStartMs >= windowMs) {
                windowStartMs = now;
                count = 1;
                windowRolledOver = true;
            } else {
                count++;
            }

            boolean allowed = count <= limit;
            int remaining = Math.max(0, limit - count);
            long elapsedMs = Math.max(0L, now - windowStartMs);
            long remainingWindowMs = Math.max(1L, windowMs - elapsedMs);
            long retryAfterSeconds = allowed ? 0L : Math.max(1L, (remainingWindowMs + 999L) / 1000L);

            return new RateLimitDecision(allowed, count, remaining, retryAfterSeconds, windowRolledOver);
        }

        public synchronized long getWindowStartMs() {
            return windowStartMs;
        }

        public synchronized int getCount() {
            return count;
        }
    }
}
