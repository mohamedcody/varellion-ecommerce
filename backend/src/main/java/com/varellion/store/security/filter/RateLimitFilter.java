package com.varellion.store.security.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

@Component
@Slf4j
public class RateLimitFilter extends OncePerRequestFilter {

    public static final String BUCKET_AUTH = "AUTH";
    public static final String BUCKET_ORDER_LOOKUP = "ORDER_LOOKUP";
    public static final String BUCKET_EXPENSIVE = "EXPENSIVE";
    public static final String BUCKET_ORDER_GUEST_CREATE = "ORDER_GUEST_CREATE";
    public static final String BUCKET_ORDER_AUTH_CREATE = "ORDER_AUTH_CREATE";
    public static final String BUCKET_ORDER_COD_CONVERT = "ORDER_COD_CONVERT";

    private static final int AUTH_LIMIT_PER_MINUTE = 20;
    private static final int ORDER_LOOKUP_LIMIT_PER_MINUTE = 15;
    private static final int EXPENSIVE_LIMIT_PER_MINUTE = 5;
    private static final int ORDER_GUEST_CREATE_LIMIT = 5;
    private static final int ORDER_AUTH_CREATE_LIMIT = 15;
    private static final int ORDER_COD_CONVERT_LIMIT = 10;
    private static final long WINDOW_MS = 60_000L;
    private static final long ORDER_WINDOW_MS = 600_000L;
    private static final long TTL_BUFFER_MS = 60_000L;
    private static final long DEFAULT_MAX_ENTRIES = 50_000L;
    private static final long DEFAULT_EXPENSIVE_MAX_ENTRIES = 20_000L;
    private static final long REJECTION_SPIKE_LOG_INTERVAL = 100L;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ClientIpResolver clientIpResolver;
    private final RateLimitStore rateLimitStore;
    private final LongSupplier clock;
    @Nullable
    private final MeterRegistry meterRegistry;
    private final ConcurrentMap<String, BucketPolicy> bucketPolicies = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, AtomicLong> rejectionCounters = new ConcurrentHashMap<>();

    @Autowired
    public RateLimitFilter(
            ClientIpResolver clientIpResolver,
            ObjectProvider<RateLimitStore> rateLimitStoreProvider,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            @Value("${app.security.rate-limit.max-entries-per-bucket:50000}") long maxEntriesPerBucket) {
        this(
                clientIpResolver,
                rateLimitStoreProvider.getIfAvailable(CaffeineRateLimitStore::new),
                maxEntriesPerBucket,
                meterRegistryProvider.getIfAvailable(),
                System::currentTimeMillis
        );
    }

    public RateLimitFilter(ClientIpResolver clientIpResolver) {
        this(clientIpResolver, new CaffeineRateLimitStore(), DEFAULT_MAX_ENTRIES, null, System::currentTimeMillis);
    }

    public RateLimitFilter(ClientIpResolver clientIpResolver, long maxEntriesPerBucket) {
        this(clientIpResolver, new CaffeineRateLimitStore(), maxEntriesPerBucket, null, System::currentTimeMillis);
    }

    public RateLimitFilter(ClientIpResolver clientIpResolver, RateLimitStore rateLimitStore) {
        this(clientIpResolver, rateLimitStore, DEFAULT_MAX_ENTRIES, null, System::currentTimeMillis);
    }

    public RateLimitFilter(
            ClientIpResolver clientIpResolver,
            RateLimitStore rateLimitStore,
            long maxEntriesPerBucket,
            LongSupplier clock) {
        this(clientIpResolver, rateLimitStore, maxEntriesPerBucket, null, clock);
    }

    /**
     * Default constructor for testing or backwards compatibility.
     */
    public RateLimitFilter() {
        this(new ClientIpResolver(""));
    }

    private RateLimitFilter(
            ClientIpResolver clientIpResolver,
            RateLimitStore rateLimitStore,
            long maxEntriesPerBucket,
            @Nullable MeterRegistry meterRegistry,
            LongSupplier clock) {
        this.clientIpResolver = Objects.requireNonNull(clientIpResolver, "clientIpResolver must not be null");
        this.rateLimitStore = Objects.requireNonNull(rateLimitStore, "rateLimitStore must not be null");
        this.meterRegistry = meterRegistry;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");

        long effectiveMaxEntries = maxEntriesPerBucket > 0 ? maxEntriesPerBucket : DEFAULT_MAX_ENTRIES;
        long expensiveMaxEntries = Math.min(effectiveMaxEntries, DEFAULT_EXPENSIVE_MAX_ENTRIES);

        registerBucketPolicy(new BucketPolicy(
                BUCKET_AUTH, AUTH_LIMIT_PER_MINUTE, WINDOW_MS, effectiveMaxEntries, WINDOW_MS + TTL_BUFFER_MS));
        registerBucketPolicy(new BucketPolicy(
                BUCKET_ORDER_LOOKUP, ORDER_LOOKUP_LIMIT_PER_MINUTE, WINDOW_MS, effectiveMaxEntries, WINDOW_MS + TTL_BUFFER_MS));
        registerBucketPolicy(new BucketPolicy(
                BUCKET_EXPENSIVE, EXPENSIVE_LIMIT_PER_MINUTE, WINDOW_MS, expensiveMaxEntries, WINDOW_MS + TTL_BUFFER_MS));
        registerBucketPolicy(new BucketPolicy(
                BUCKET_ORDER_GUEST_CREATE, ORDER_GUEST_CREATE_LIMIT, ORDER_WINDOW_MS, effectiveMaxEntries, ORDER_WINDOW_MS + TTL_BUFFER_MS));
        registerBucketPolicy(new BucketPolicy(
                BUCKET_ORDER_AUTH_CREATE, ORDER_AUTH_CREATE_LIMIT, ORDER_WINDOW_MS, effectiveMaxEntries, ORDER_WINDOW_MS + TTL_BUFFER_MS));
        registerBucketPolicy(new BucketPolicy(
                BUCKET_ORDER_COD_CONVERT, ORDER_COD_CONVERT_LIMIT, ORDER_WINDOW_MS, effectiveMaxEntries, ORDER_WINDOW_MS + TTL_BUFFER_MS));
    }

    /**
     * Registers a bounded rate-limit bucket policy and binds optional Micrometer gauges.
     */
    protected final void registerBucketPolicy(BucketPolicy policy) {
        bucketPolicies.put(policy.name(), policy);
        rateLimitStore.registerBucket(policy.name(), policy.maxEntries(), policy.expireAfterWriteMs());
        rejectionCounters.computeIfAbsent(policy.name(), k -> new AtomicLong(0));

        if (meterRegistry != null) {
            Gauge.builder("varellion.rate_limit.cache.size", rateLimitStore,
                            store -> {
                                RateLimitStore.BucketStats stats = store.getStats().get(policy.name());
                                return stats != null ? stats.estimatedSize() : 0.0;
                            })
                    .tag("bucket", policy.name())
                    .description("Estimated entries currently tracked in rate limit bucket")
                    .register(meterRegistry);

            Gauge.builder("varellion.rate_limit.cache.evictions", rateLimitStore,
                            store -> {
                                RateLimitStore.BucketStats stats = store.getStats().get(policy.name());
                                return stats != null ? stats.evictionCount() : 0.0;
                            })
                    .tag("bucket", policy.name())
                    .description("Total cache evictions for rate limit bucket")
                    .register(meterRegistry);
        }
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        BucketPolicy policy = resolvePolicy(request);

        // Bypass non-rate-limited paths and preflight CORS requests
        if (policy == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = getClientIp(request);
        long now = clock.getAsLong();

        RateLimitStore.RateLimitDecision decision =
                rateLimitStore.consume(policy.name(), clientIp, policy.limit(), policy.windowMs(), now);

        response.setHeader("X-RateLimit-Limit", String.valueOf(policy.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

        // If threshold exceeded: respond immediately with 429 Too Many Requests
        if (!decision.allowed()) {
            recordRejection(policy, clientIp, request.getRequestURI(), decision);

            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));

            Map<String, Object> errorBody = new LinkedHashMap<>();
            errorBody.put("timestamp", LocalDateTime.now().toString());
            errorBody.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
            errorBody.put("error", "Too Many Requests");
            errorBody.put("message", "You have exceeded the rate limit. Please try again after "
                    + decision.retryAfterSeconds() + " seconds.");
            errorBody.put("path", request.getRequestURI());

            objectMapper.writeValue(response.getOutputStream(), errorBody);
            return;
        }

        filterChain.doFilter(request, response);
    }

    @Nullable
    protected BucketPolicy resolvePolicy(HttpServletRequest request) {
        String method = request.getMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            return null;
        }

        String path = normalizePath(request.getRequestURI());
        if (path == null) {
            return null;
        }

        if ("POST".equalsIgnoreCase(method)) {
            if ("/api/orders/guest".equals(path)) {
                return bucketPolicies.get(BUCKET_ORDER_GUEST_CREATE);
            }
            if ("/api/orders".equals(path)) {
                return bucketPolicies.get(BUCKET_ORDER_AUTH_CREATE);
            }
            if ("/api/orders/convert-to-cod".equals(path)) {
                return bucketPolicies.get(BUCKET_ORDER_COD_CONVERT);
            }
        }

        if (path.startsWith("/api/auth")) {
            return bucketPolicies.get(BUCKET_AUTH);
        }
        if (path.startsWith("/api/orders/lookup") || path.startsWith("/api/orders/track")) {
            return bucketPolicies.get(BUCKET_ORDER_LOOKUP);
        }
        if (path.startsWith("/api/upload") || path.startsWith("/api/ai")) {
            return bucketPolicies.get(BUCKET_EXPENSIVE);
        }
        return null;
    }

    @Nullable
    private String normalizePath(@Nullable String path) {
        if (path == null) {
            return null;
        }
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }

    private void recordRejection(
            BucketPolicy policy,
            String clientIp,
            String path,
            RateLimitStore.RateLimitDecision decision) {
        log.warn("Rate limit exceeded for IP: {} on path: {} (bucket={}, count={}/{}, retryAfter={}s)",
                clientIp, path, policy.name(), decision.currentCount(), policy.limit(), decision.retryAfterSeconds());

        if (meterRegistry != null) {
            meterRegistry.counter("varellion.rate_limit.rejections", "bucket", policy.name()).increment();
        }

        long totalBucketRejections = rejectionCounters
                .computeIfAbsent(policy.name(), k -> new AtomicLong(0))
                .incrementAndGet();

        if (totalBucketRejections % REJECTION_SPIKE_LOG_INTERVAL == 0) {
            RateLimitStore.BucketStats stats = rateLimitStore.getStats().get(policy.name());
            log.warn("Rate limit rejection spike detected: bucket={}, totalRejections={}, cacheSize={}, evictions={}, hitRate={}",
                    policy.name(),
                    totalBucketRejections,
                    stats != null ? stats.estimatedSize() : -1,
                    stats != null ? stats.evictionCount() : -1,
                    stats != null ? String.format("%.3f", stats.hitRate()) : "N/A");
        }
    }

    /**
     * Returns per-bucket cache statistics for diagnostics and monitoring.
     */
    public Map<String, RateLimitStore.BucketStats> getCacheStats() {
        return rateLimitStore.getStats();
    }

    /**
     * Returns cumulative 429 rejection count observed for a bucket.
     */
    public long getRejectionCount(String bucketName) {
        AtomicLong counter = rejectionCounters.get(bucketName);
        return counter != null ? counter.get() : 0L;
    }

    /**
     * SEC-04: Resolves client IP through centralized ClientIpResolver.
     * When operating behind a trusted reverse proxy (Nginx, Docker bridge, loopback),
     * securely inspects X-Forwarded-For (right-to-left traversal) and X-Real-IP
     * while completely rejecting spoofed headers from untrusted direct connections.
     */
    private String getClientIp(HttpServletRequest request) {
        return clientIpResolver.resolveClientIp(request);
    }

    public record BucketPolicy(
            String name,
            int limit,
            long windowMs,
            long maxEntries,
            long expireAfterWriteMs
    ) {
    }
}
