package com.varellion.store.security.filter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.varellion.store.order.service.OrderService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Post-authentication checkout throttle filter enforcing account-level and
 * normalized Egyptian phone-level rate limits on order creation endpoints.
 * <p>
 * Registered in {@code SecurityConfig} immediately after {@code JwtAuthenticationFilter}
 * so {@link SecurityContextHolder} already holds the verified principal for authenticated
 * requests while guest requests can be inspected safely via a bounded repeatable-read wrapper.
 */
@Component
@Slf4j
public class OrderCheckoutThrottleFilter extends OncePerRequestFilter {

    public static final String BUCKET_ORDER_USER = "ORDER_USER_CREATE";
    public static final String BUCKET_ORDER_GUEST_PHONE = "ORDER_GUEST_PHONE";

    public static final int ORDER_USER_LIMIT = 5;
    public static final int ORDER_GUEST_PHONE_LIMIT = 3;
    public static final long ORDER_WINDOW_MS = 600_000L;
    public static final int MAX_CACHED_BODY_BYTES = 64 * 1024;

    private static final long TTL_BUFFER_MS = 60_000L;
    private static final long DEFAULT_MAX_ENTRIES = 50_000L;
    private static final String PATH_ORDER_AUTH = "/api/orders";
    private static final String PATH_ORDER_GUEST = "/api/orders/guest";

    private final RateLimitStore rateLimitStore;
    private final ObjectMapper objectMapper;
    private final LongSupplier clock;

    @Autowired
    public OrderCheckoutThrottleFilter(
            ObjectProvider<RateLimitStore> rateLimitStoreProvider,
            ObjectProvider<ObjectMapper> objectMapperProvider,
            @Value("${app.security.rate-limit.max-entries-per-bucket:50000}") long maxEntriesPerBucket) {
        this(
                rateLimitStoreProvider.getIfAvailable(CaffeineRateLimitStore::new),
                objectMapperProvider.getIfAvailable(ObjectMapper::new),
                maxEntriesPerBucket,
                System::currentTimeMillis
        );
    }

    public OrderCheckoutThrottleFilter() {
        this(new CaffeineRateLimitStore(), new ObjectMapper(), DEFAULT_MAX_ENTRIES, System::currentTimeMillis);
    }

    public OrderCheckoutThrottleFilter(RateLimitStore rateLimitStore) {
        this(rateLimitStore, new ObjectMapper(), DEFAULT_MAX_ENTRIES, System::currentTimeMillis);
    }

    public OrderCheckoutThrottleFilter(RateLimitStore rateLimitStore, long maxEntriesPerBucket, LongSupplier clock) {
        this(rateLimitStore, new ObjectMapper(), maxEntriesPerBucket, clock);
    }

    private OrderCheckoutThrottleFilter(
            RateLimitStore rateLimitStore,
            ObjectMapper objectMapper,
            long maxEntriesPerBucket,
            LongSupplier clock) {
        this.rateLimitStore = Objects.requireNonNull(rateLimitStore, "rateLimitStore must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");

        long effectiveMaxEntries = maxEntriesPerBucket > 0 ? maxEntriesPerBucket : DEFAULT_MAX_ENTRIES;
        long expireAfterWriteMs = ORDER_WINDOW_MS + TTL_BUFFER_MS;

        this.rateLimitStore.registerBucket(BUCKET_ORDER_USER, effectiveMaxEntries, expireAfterWriteMs);
        this.rateLimitStore.registerBucket(BUCKET_ORDER_GUEST_PHONE, effectiveMaxEntries, expireAfterWriteMs);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = normalizePath(request.getRequestURI());
        if (PATH_ORDER_AUTH.equals(path)) {
            handleAuthenticatedOrder(request, response, filterChain);
            return;
        }
        if (PATH_ORDER_GUEST.equals(path)) {
            handleGuestOrder(request, response, filterChain);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void handleAuthenticatedOrder(HttpServletRequest request,
                                          HttpServletResponse response,
                                          FilterChain filterChain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            String principalName = auth.getName();
            if (principalName != null && !principalName.isBlank()) {
                String key = "user:" + principalName;
                RateLimitStore.RateLimitDecision decision = rateLimitStore.consume(
                        BUCKET_ORDER_USER, key, ORDER_USER_LIMIT, ORDER_WINDOW_MS, clock.getAsLong());

                response.setHeader("X-RateLimit-Limit", String.valueOf(ORDER_USER_LIMIT));
                response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

                if (!decision.allowed()) {
                    log.warn("Authenticated order checkout rate limit exceeded for user={} on path={} (count={}/{}, retryAfter={}s)",
                            principalName, request.getRequestURI(), decision.currentCount(), ORDER_USER_LIMIT, decision.retryAfterSeconds());
                    writeTooManyRequests(request, response, decision);
                    return;
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private void handleGuestOrder(HttpServletRequest request,
                                  HttpServletResponse response,
                                  FilterChain filterChain) throws ServletException, IOException {
        // Avoid buffering oversized payloads into memory; pass through without OOM
        long contentLength = request.getContentLengthLong();
        if (contentLength > MAX_CACHED_BODY_BYTES) {
            log.debug("Skipping guest phone body inspection for oversized request (contentLength={})", contentLength);
            filterChain.doFilter(request, response);
            return;
        }

        ServletInputStream originalStream = request.getInputStream();
        byte[] buffer = new byte[4096];
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int totalRead = 0;

        while (totalRead <= MAX_CACHED_BODY_BYTES) {
            int maxToRead = Math.min(buffer.length, (MAX_CACHED_BODY_BYTES + 1) - totalRead);
            int bytesRead = originalStream.read(buffer, 0, maxToRead);
            if (bytesRead == -1) {
                break;
            }
            baos.write(buffer, 0, bytesRead);
            totalRead += bytesRead;
        }

        byte[] captured = baos.toByteArray();
        if (totalRead > MAX_CACHED_BODY_BYTES) {
            log.debug("Guest order payload exceeded {} bytes; passing through without body caching", MAX_CACHED_BODY_BYTES);
            HttpServletRequest replayRequest = new ReplayPrefixHttpServletRequest(request, captured, originalStream);
            filterChain.doFilter(replayRequest, response);
            return;
        }

        HttpServletRequest wrappedRequest = new CachedBodyHttpServletRequest(request, captured);
        String normalizedPhone = extractAndNormalizeCustomerPhone(captured);

        if (!normalizedPhone.isBlank()) {
            String key = "phone:" + normalizedPhone;
            RateLimitStore.RateLimitDecision decision = rateLimitStore.consume(
                    BUCKET_ORDER_GUEST_PHONE, key, ORDER_GUEST_PHONE_LIMIT, ORDER_WINDOW_MS, clock.getAsLong());

            response.setHeader("X-RateLimit-Limit", String.valueOf(ORDER_GUEST_PHONE_LIMIT));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

            if (!decision.allowed()) {
                log.warn("Guest order checkout rate limit exceeded for phone={} on path={} (count={}/{}, retryAfter={}s)",
                        maskPhoneForLog(normalizedPhone), request.getRequestURI(),
                        decision.currentCount(), ORDER_GUEST_PHONE_LIMIT, decision.retryAfterSeconds());
                writeTooManyRequests(request, response, decision);
                return;
            }
        }

        filterChain.doFilter(wrappedRequest, response);
    }

    private String extractAndNormalizeCustomerPhone(byte[] bodyBytes) {
        if (bodyBytes == null || bodyBytes.length == 0) {
            return "";
        }
        try {
            JsonNode root = objectMapper.readTree(bodyBytes);
            if (root != null && root.isObject()) {
                JsonNode phoneNode = root.get("customerPhone");
                if (phoneNode != null && phoneNode.isTextual()) {
                    return OrderService.normalizeEgyptianPhone(phoneNode.asText());
                }
            }
        } catch (IOException ex) {
            log.debug("Unable to parse guest order JSON for phone throttling: {}", ex.getMessage());
        }
        return "";
    }

    private void writeTooManyRequests(HttpServletRequest request,
                                      HttpServletResponse response,
                                      RateLimitStore.RateLimitDecision decision) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));

        Map<String, Object> errorBody = new LinkedHashMap<>();
        errorBody.put("timestamp", LocalDateTime.now().toString());
        errorBody.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
        errorBody.put("error", "Too Many Requests");
        errorBody.put("message", "You have exceeded the order rate limit. Please try again after "
                + decision.retryAfterSeconds() + " seconds.");
        errorBody.put("path", request.getRequestURI());

        objectMapper.writeValue(response.getOutputStream(), errorBody);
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

    private static String maskPhoneForLog(String phone) {
        if (phone.length() <= 4) {
            return "****";
        }
        return "*******" + phone.substring(phone.length() - 4);
    }

    private static Charset resolveCharset(@Nullable String encoding) {
        if (encoding == null || encoding.isBlank()) {
            return StandardCharsets.UTF_8;
        }
        try {
            return Charset.forName(encoding);
        } catch (Exception ex) {
            return StandardCharsets.UTF_8;
        }
    }

    /**
     * Bounded repeatable-read wrapper allowing filter inspection and downstream {@code @RequestBody} binding.
     */
    private static final class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

        private final byte[] cachedBody;

        private CachedBodyHttpServletRequest(HttpServletRequest request, byte[] cachedBody) {
            super(request);
            this.cachedBody = cachedBody;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream bais = new ByteArrayInputStream(cachedBody);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return bais.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    // Synchronous stream
                }

                @Override
                public int read() {
                    return bais.read();
                }

                @Override
                public int read(byte[] b, int off, int len) {
                    return bais.read(b, off, len);
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), resolveCharset(getCharacterEncoding())));
        }
    }

    /**
     * Streaming wrapper that replays up to 64KB+1 already-read prefix bytes followed by the remainder
     * of the original servlet input stream when a request exceeds {@link #MAX_CACHED_BODY_BYTES}.
     */
    private static final class ReplayPrefixHttpServletRequest extends HttpServletRequestWrapper {

        private final byte[] prefix;
        private final ServletInputStream delegate;

        private ReplayPrefixHttpServletRequest(HttpServletRequest request, byte[] prefix, ServletInputStream delegate) {
            super(request);
            this.prefix = prefix;
            this.delegate = delegate;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream prefixStream = new ByteArrayInputStream(prefix);
            return new ServletInputStream() {
                private boolean prefixExhausted = false;

                @Override
                public boolean isFinished() {
                    return prefixExhausted && delegate.isFinished();
                }

                @Override
                public boolean isReady() {
                    return !prefixExhausted || delegate.isReady();
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    delegate.setReadListener(readListener);
                }

                @Override
                public int read() throws IOException {
                    if (!prefixExhausted) {
                        int b = prefixStream.read();
                        if (b != -1) {
                            return b;
                        }
                        prefixExhausted = true;
                    }
                    return delegate.read();
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    if (!prefixExhausted) {
                        int n = prefixStream.read(b, off, len);
                        if (n != -1) {
                            return n;
                        }
                        prefixExhausted = true;
                    }
                    return delegate.read(b, off, len);
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), resolveCharset(getCharacterEncoding())));
        }
    }
}
