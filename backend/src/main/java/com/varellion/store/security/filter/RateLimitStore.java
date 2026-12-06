package com.varellion.store.security.filter;

import java.util.Map;

/**
 * Storage and atomic window-evaluation abstraction for {@link RateLimitFilter}.
 * <p>
 * Single-instance deployments use {@link CaffeineRateLimitStore} with bounded per-bucket
 * Window TinyLFU caches. Multi-instance horizontal scaling can swap in a Redis-backed
 * implementation without changing filter or endpoint policy logic.
 */
public interface RateLimitStore {

    /**
     * Registers an isolated bucket with bounded capacity and write-expiration TTL.
     *
     * @param bucketName         unique bucket identifier (e.g., AUTH, ORDER_LOOKUP, EXPENSIVE)
     * @param maxEntries         maximum tracked keys retained in this bucket
     * @param expireAfterWriteMs entry expiration duration in milliseconds (window + safety buffer)
     */
    void registerBucket(String bucketName, long maxEntries, long expireAfterWriteMs);

    /**
     * Atomically increments the request counter for {@code key} inside {@code bucketName}
     * and evaluates it against {@code limit} over {@code windowMs}.
     *
     * @param bucketName target bucket identifier
     * @param key        client/user/phone rate-limit key
     * @param limit      maximum allowed requests per window
     * @param windowMs   window duration in milliseconds
     * @param nowMs      current epoch timestamp in milliseconds
     * @return immutable evaluation result including remaining quota and retry-after seconds
     */
    RateLimitDecision consume(String bucketName, String key, int limit, long windowMs, long nowMs);

    /**
     * Returns diagnostic statistics keyed by bucket name.
     */
    Map<String, BucketStats> getStats();

    record RateLimitDecision(
            boolean allowed,
            int currentCount,
            int remaining,
            long retryAfterSeconds,
            boolean windowRolledOver
    ) {
        public RateLimitDecision(boolean allowed, int currentCount, int remaining, long retryAfterSeconds) {
            this(allowed, currentCount, remaining, retryAfterSeconds, false);
        }
    }

    record BucketStats(
            long estimatedSize,
            long maxSize,
            long hitCount,
            long missCount,
            long evictionCount,
            double hitRate
    ) {
    }
}
