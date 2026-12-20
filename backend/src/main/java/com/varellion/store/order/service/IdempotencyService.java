package com.varellion.store.order.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.varellion.store.common.exception.BusinessException;
import com.varellion.store.order.dto.OrderResponseDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

/**
 * Service managing bounded, scope-isolated in-memory idempotency cache for order submissions.
 * Prevents replay attacks, duplicate orders, cross-principal cache collisions, unbounded growth,
 * and double stock reservation.
 * TTL: 15 minutes. Max entries: 10,000.
 */
@Service
@Slf4j
public class IdempotencyService {

    private static final long TTL_MILLIS = 15 * 60 * 1000L; // 15 minutes
    private static final long MAX_CACHE_ENTRIES = 10_000L;
    private static final int MAX_KEY_LENGTH = 256;

    private static class CacheEntry {
        final OrderResponseDto response;
        final Instant expiresAt;
        final boolean inFlight;

        CacheEntry(OrderResponseDto response, Instant expiresAt) {
            this.response = response;
            this.expiresAt = expiresAt;
            this.inFlight = false;
        }

        CacheEntry(Instant expiresAt) {
            this.response = null;
            this.expiresAt = expiresAt;
            this.inFlight = true;
        }
    }

    private final Cache<String, CacheEntry> cache = Caffeine.newBuilder()
            .maximumSize(MAX_CACHE_ENTRIES)
            .expireAfterWrite(Duration.ofMillis(TTL_MILLIS))
            .build();

    /**
     * Executes the order creation supplier idempotently under a global scope.
     * Prefer {@link #execute(String, String, Supplier)} for caller isolation.
     */
    public OrderResponseDto execute(String key, Supplier<OrderResponseDto> action) {
        return execute("global", key, action);
    }

    /**
     * Executes the order creation supplier idempotently, scoped to the caller identity
     * so two different customers can never read each other's cached order response.
     *
     * @param scope  Caller scope identifier (e.g. {@code user:<username>} or {@code guest:<phone>})
     * @param key    The client-supplied Idempotency-Key
     * @param action The authoritative order creation logic
     * @return OrderResponseDto (either fresh or cached)
     */
    public OrderResponseDto execute(String scope, String key, Supplier<OrderResponseDto> action) {
        if (key == null || key.isBlank()) {
            return action.get();
        }

        String trimmedKey = key.trim();
        if (trimmedKey.length() > MAX_KEY_LENGTH) {
            throw new BusinessException("مفتاح منع التكرار (Idempotency-Key) يتجاوز الطول المسموح به", HttpStatus.BAD_REQUEST);
        }

        String safeScope = (scope != null && !scope.isBlank()) ? scope.trim() : "global";
        String scopedKey = safeScope + "::" + trimmedKey;

        Instant now = Instant.now();
        Instant inFlightExpiry = now.plusSeconds(30); // 30s max for in-flight requests
        CacheEntry inFlightEntry = new CacheEntry(inFlightExpiry);

        CacheEntry existing = cache.asMap().putIfAbsent(scopedKey, inFlightEntry);
        if (existing != null) {
            if (existing.inFlight && existing.expiresAt.isAfter(now)) {
                throw new BusinessException("طلبك قيد المعالجة حالياً، يرجى الانتظار", HttpStatus.CONFLICT);
            }
            if (!existing.inFlight && existing.expiresAt.isAfter(now)) {
                log.info("Returning cached order response for duplicate Idempotency-Key (scope={})", safeScope);
                return existing.response;
            }
            // Expired entry: atomically replace with fresh in-flight marker
            if (!cache.asMap().replace(scopedKey, existing, inFlightEntry)) {
                throw new BusinessException("طلبك قيد المعالجة حالياً، يرجى الانتظار", HttpStatus.CONFLICT);
            }
        }

        try {
            OrderResponseDto result = action.get();
            cache.put(scopedKey, new CacheEntry(result, now.plusMillis(TTL_MILLIS)));
            return result;
        } catch (RuntimeException e) {
            cache.asMap().remove(scopedKey, inFlightEntry);
            throw e;
        }
    }
}
