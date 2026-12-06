package com.varellion.store.security;

import com.varellion.store.security.filter.CaffeineRateLimitStore;
import com.varellion.store.security.filter.ClientIpResolver;
import com.varellion.store.security.filter.OrderCheckoutThrottleFilter;
import com.varellion.store.security.filter.RateLimitFilter;
import com.varellion.store.security.filter.RateLimitStore;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RateLimitFilterTest {

    private static final String TRUSTED_PROXIES = "127.0.0.1,::1,172.28.0.10/32";
    private RateLimitFilter rateLimitFilter;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        ClientIpResolver resolver = new ClientIpResolver(TRUSTED_PROXIES);
        rateLimitFilter = new RateLimitFilter(resolver);
        filterChain = mock(FilterChain.class);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should allow requests within rate limit")
    void testRequestsWithinLimit() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRemoteAddr("192.168.1.100");
        MockHttpServletResponse response = new MockHttpServletResponse();

        rateLimitFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(200);
        verify(filterChain, times(1)).doFilter(request, response);
    }

    @Test
    @DisplayName("Should block requests exceeding rate limit (20 requests for /api/auth)")
    void testRequestsExceedingLimit() throws ServletException, IOException {
        String clientIp = "192.168.1.200";

        // Perform 20 requests (within limit)
        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(clientIp);
            MockHttpServletResponse res = new MockHttpServletResponse();
            rateLimitFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        // 21st request should be rejected with 429 Too Many Requests
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr(clientIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getContentAsString()).contains("Too Many Requests");
        assertThat(blockedRes.getContentAsString()).contains("429");
    }

    @Test
    @DisplayName("Should bypass OPTIONS requests and non-rate-limited paths")
    void testBypassOptionsAndPublicPaths() throws ServletException, IOException {
        MockHttpServletRequest optionsReq = new MockHttpServletRequest("OPTIONS", "/api/auth/login");
        optionsReq.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse optionsRes = new MockHttpServletResponse();

        rateLimitFilter.doFilter(optionsReq, optionsRes, filterChain);
        assertThat(optionsRes.getStatus()).isEqualTo(200);
        verify(filterChain, times(1)).doFilter(optionsReq, optionsRes);

        MockHttpServletRequest catalogReq = new MockHttpServletRequest("GET", "/api/products");
        catalogReq.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse catalogRes = new MockHttpServletResponse();

        rateLimitFilter.doFilter(catalogReq, catalogRes, filterChain);
        assertThat(catalogRes.getStatus()).isEqualTo(200);
        verify(filterChain, times(1)).doFilter(catalogReq, catalogRes);
    }

    @Test
    @DisplayName("Should block order lookup requests exceeding 15 per minute")
    void testOrderLookupRateLimiting() throws ServletException, IOException {
        String clientIp = "192.168.1.50";

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/orders/lookup");
            req.setRemoteAddr(clientIp);
            MockHttpServletResponse res = new MockHttpServletResponse();
            rateLimitFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("GET", "/api/orders/track");
        blockedReq.setRemoteAddr(clientIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getContentAsString()).contains("Too Many Requests");
    }

    @Test
    @DisplayName("SEC-04: Two different clients behind trusted Nginx (172.28.0.10/32) have independent buckets")
    void testDifferentClientsBehindNginxDoNotShareBucket() throws ServletException, IOException {
        String nginxProxyIp = "172.28.0.10"; // Dedicated Nginx static IP
        String clientA = "203.0.113.10";
        String clientB = "203.0.113.20";

        // Client A consumes all 20 allowed auth requests
        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest reqA = new MockHttpServletRequest("POST", "/api/auth/login");
            reqA.setRemoteAddr(nginxProxyIp);
            reqA.addHeader("X-Forwarded-For", clientA);
            MockHttpServletResponse resA = new MockHttpServletResponse();
            rateLimitFilter.doFilter(reqA, resA, filterChain);
            assertThat(resA.getStatus()).isEqualTo(200);
        }

        // Client A's 21st request should be blocked
        MockHttpServletRequest reqABlocked = new MockHttpServletRequest("POST", "/api/auth/login");
        reqABlocked.setRemoteAddr(nginxProxyIp);
        reqABlocked.addHeader("X-Forwarded-For", clientA);
        MockHttpServletResponse resABlocked = new MockHttpServletResponse();
        rateLimitFilter.doFilter(reqABlocked, resABlocked, filterChain);
        assertThat(resABlocked.getStatus()).isEqualTo(429);

        // Client B sending their first request through the SAME Nginx proxy must NOT be blocked!
        MockHttpServletRequest reqB = new MockHttpServletRequest("POST", "/api/auth/login");
        reqB.setRemoteAddr(nginxProxyIp);
        reqB.addHeader("X-Forwarded-For", clientB);
        MockHttpServletResponse resB = new MockHttpServletResponse();
        rateLimitFilter.doFilter(reqB, resB, filterChain);
        assertThat(resB.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("SEC-04: Malicious Frontend container (172.28.0.30) CANNOT spoof client IP or choose another user's bucket")
    void testFrontendContainerCannotEvadeRateLimitingOrSpoofOtherUsers() throws ServletException, IOException {
        String frontendIp = "172.28.0.30"; // Frontend container on same Docker network

        // Frontend container attempts to rotate spoofed XFF headers for every request
        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(frontendIp);
            req.addHeader("X-Forwarded-For", "203.0.113." + i); // Spoofed user IP
            MockHttpServletResponse res = new MockHttpServletResponse();
            rateLimitFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        // Because frontendIp is NOT in 172.28.0.10/32, all requests were keyed to 172.28.0.30!
        // The 21st request from frontend must be BLOCKED
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr(frontendIp);
        blockedReq.addHeader("X-Forwarded-For", "203.0.113.99");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getContentAsString()).contains("Too Many Requests");
    }

    @Test
    @DisplayName("SEC-04: Untrusted direct client cannot evade rate limits by forging X-Forwarded-For")
    void testUntrustedClientCannotEvadeRateLimitingByForgingXff() throws ServletException, IOException {
        String attackerDirectIp = "203.0.113.77"; // Untrusted direct connection

        // Attacker attempts to rotate forged X-Forwarded-For IPs on every request
        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(attackerDirectIp);
            req.addHeader("X-Forwarded-For", "198.51.100." + i); // Spoofed IP
            MockHttpServletResponse res = new MockHttpServletResponse();
            rateLimitFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        // 21st request from the same attacker (even with a new fake IP) must be BLOCKED
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr(attackerDirectIp);
        blockedReq.addHeader("X-Forwarded-For", "1.2.3.4");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getContentAsString()).contains("Too Many Requests");
    }

    @Test
    @DisplayName("SEC-04: Duplicate XFF headers behind Nginx resolve authentic client correctly in rate limiting")
    void testDuplicateHeadersInRateLimiting() throws ServletException, IOException {
        String nginxProxyIp = "172.28.0.10";
        String victimIp = "203.0.113.88";

        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(nginxProxyIp);
            req.addHeader("X-Forwarded-For", "1.1.1.1");       // Forged client header
            req.addHeader("X-Forwarded-For", victimIp);        // Appended by proxy
            MockHttpServletResponse res = new MockHttpServletResponse();
            rateLimitFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr(nginxProxyIp);
        blockedReq.addHeader("X-Forwarded-For", "1.1.1.1");
        blockedReq.addHeader("X-Forwarded-For", victimIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("SEC-03: Cache remains bounded under >50,000 IP flood and active attacker still gets 429 (no fail-open)")
    void testHighCardinalityFloodDoesNotFailOpenOrEvictActiveAttacker() throws ServletException, IOException {
        ClientIpResolver resolver = new ClientIpResolver(TRUSTED_PROXIES);
        CaffeineRateLimitStore store = new CaffeineRateLimitStore();
        RateLimitFilter filter = new RateLimitFilter(resolver, store);
        FilterChain noOpChain = (req, res) -> {};

        String attackerIp = "198.51.100.66";

        // Active attacker exhausts the 20-request AUTH limit and triggers 429
        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(attackerIp);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, noOpChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest initialBlockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        initialBlockedReq.setRemoteAddr(attackerIp);
        MockHttpServletResponse initialBlockedRes = new MockHttpServletResponse();
        filter.doFilter(initialBlockedReq, initialBlockedRes, noOpChain);
        assertThat(initialBlockedRes.getStatus()).isEqualTo(429);

        // Flood AUTH bucket with 60,000 distinct 1-hit spoofed/bot IPs (> 50,000 maximumSize)
        for (int i = 0; i < 60_000; i++) {
            int b2 = (i >> 16) & 0xFF;
            int b3 = (i >> 8) & 0xFF;
            int b4 = i & 0xFF;
            String coldBotIp = "10." + b2 + "." + b3 + "." + b4;

            MockHttpServletRequest floodReq = new MockHttpServletRequest("POST", "/api/auth/login");
            floodReq.setRemoteAddr(coldBotIp);
            MockHttpServletResponse floodRes = new MockHttpServletResponse();
            filter.doFilter(floodReq, floodRes, noOpChain);
            assertThat(floodRes.getStatus()).isEqualTo(200);
        }

        store.cleanUp();
        Map<String, RateLimitStore.BucketStats> stats = filter.getCacheStats();
        RateLimitStore.BucketStats authStats = stats.get(RateLimitFilter.BUCKET_AUTH);
        assertThat(authStats).isNotNull();
        assertThat(authStats.estimatedSize()).isLessThanOrEqualTo(50_000L);
        assertThat(authStats.evictionCount()).isGreaterThan(0L);

        // Active attacker MUST still be blocked with 429 (Window TinyLFU retains hot key; no fail-open)
        MockHttpServletRequest postFloodAttackerReq = new MockHttpServletRequest("POST", "/api/auth/login");
        postFloodAttackerReq.setRemoteAddr(attackerIp);
        MockHttpServletResponse postFloodAttackerRes = new MockHttpServletResponse();
        filter.doFilter(postFloodAttackerReq, postFloodAttackerRes, noOpChain);

        assertThat(postFloodAttackerRes.getStatus()).isEqualTo(429);
        assertThat(postFloodAttackerRes.getHeader("Retry-After")).isNotBlank();
        assertThat(Long.parseLong(postFloodAttackerRes.getHeader("Retry-After"))).isGreaterThan(0L);
        assertThat(postFloodAttackerRes.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
    }

    @Test
    @DisplayName("SEC-03: New attacker arriving after 55,000 cold IPs is still tracked and blocked at limit")
    void testNewAttackerTrackedAfterCacheAtCapacity() throws ServletException, IOException {
        ClientIpResolver resolver = new ClientIpResolver(TRUSTED_PROXIES);
        CaffeineRateLimitStore store = new CaffeineRateLimitStore();
        RateLimitFilter filter = new RateLimitFilter(resolver, store);
        FilterChain noOpChain = (req, res) -> {};

        // Saturate AUTH bucket past 50,000 capacity first
        for (int i = 0; i < 55_000; i++) {
            int b2 = (i >> 16) & 0xFF;
            int b3 = (i >> 8) & 0xFF;
            int b4 = i & 0xFF;
            MockHttpServletRequest floodReq = new MockHttpServletRequest("POST", "/api/auth/login");
            floodReq.setRemoteAddr("100." + b2 + "." + b3 + "." + b4);
            filter.doFilter(floodReq, new MockHttpServletResponse(), noOpChain);
        }
        store.cleanUp();

        String newAttackerIp = "198.51.100.77";
        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(newAttackerIp);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, noOpChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr(newAttackerIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, noOpChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("SEC-03: Per-bucket cache isolation prevents ORDER_LOOKUP flood from affecting EXPENSIVE or AUTH")
    void testBucketIsolationAcrossEndpoints() throws ServletException, IOException {
        ClientIpResolver resolver = new ClientIpResolver(TRUSTED_PROXIES);
        CaffeineRateLimitStore store = new CaffeineRateLimitStore();
        RateLimitFilter filter = new RateLimitFilter(resolver, store, 100L, System::currentTimeMillis);
        FilterChain noOpChain = (req, res) -> {};

        // Exhaust EXPENSIVE (5 req/min) for an attacker
        String expensiveAttacker = "203.0.113.55";
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/ai/recommend");
            req.setRemoteAddr(expensiveAttacker);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, noOpChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        // Flood ORDER_LOOKUP well beyond its 100-entry maxSize
        for (int i = 0; i < 500; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/orders/lookup");
            // Use distinct keys via XFF behind trusted proxy
            req.setRemoteAddr("172.28.0.10");
            req.addHeader("X-Forwarded-For", "198.18." + (i >> 8) + "." + (i & 0xFF));
            filter.doFilter(req, new MockHttpServletResponse(), noOpChain);
        }
        store.cleanUp();

        Map<String, RateLimitStore.BucketStats> stats = filter.getCacheStats();
        assertThat(stats.get(RateLimitFilter.BUCKET_ORDER_LOOKUP).evictionCount()).isGreaterThan(0L);
        assertThat(stats.get(RateLimitFilter.BUCKET_EXPENSIVE).evictionCount()).isZero();
        assertThat(stats.get(RateLimitFilter.BUCKET_AUTH).evictionCount()).isZero();

        // Attacker on EXPENSIVE must still be blocked on 6th request
        MockHttpServletRequest blockedExpensive = new MockHttpServletRequest("POST", "/api/upload");
        blockedExpensive.setRemoteAddr(expensiveAttacker);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedExpensive, blockedRes, noOpChain);
        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("SEC-03: WindowCounter resets deterministically after window expires and tracks remaining/Retry-After")
    void testWindowCounterRolloverAndDiagnostics() throws ServletException, IOException {
        AtomicLong fakeClock = new AtomicLong(1_000_000L);
        ClientIpResolver resolver = new ClientIpResolver(TRUSTED_PROXIES);
        CaffeineRateLimitStore store = new CaffeineRateLimitStore();
        RateLimitFilter filter = new RateLimitFilter(resolver, store, 50_000L, fakeClock::get);

        String clientIp = "192.0.2.99";

        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(clientIp);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(res.getHeader("X-RateLimit-Limit")).isEqualTo("20");
            assertThat(res.getHeader("X-RateLimit-Remaining")).isEqualTo(String.valueOf(19 - i));
        }

        // Advance 10s within same 60s window -> still blocked with Retry-After = 50s
        fakeClock.addAndGet(10_000L);
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr(clientIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, filterChain);
        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isEqualTo("50");
        assertThat(filter.getRejectionCount(RateLimitFilter.BUCKET_AUTH)).isEqualTo(1L);

        // Advance past window (another 50s -> total 60s elapsed) -> window rolls over
        fakeClock.addAndGet(50_000L);
        MockHttpServletRequest resetReq = new MockHttpServletRequest("POST", "/api/auth/login");
        resetReq.setRemoteAddr(clientIp);
        MockHttpServletResponse resetRes = new MockHttpServletResponse();
        filter.doFilter(resetReq, resetRes, filterChain);
        assertThat(resetRes.getStatus()).isEqualTo(200);
        assertThat(resetRes.getHeader("X-RateLimit-Remaining")).isEqualTo("19");

        // Verify backward-compatible no-arg constructor still works
        RateLimitFilter defaultFilter = new RateLimitFilter();
        assertThat(defaultFilter.getCacheStats()).containsKeys(
                RateLimitFilter.BUCKET_AUTH,
                RateLimitFilter.BUCKET_ORDER_LOOKUP,
                RateLimitFilter.BUCKET_EXPENSIVE,
                RateLimitFilter.BUCKET_ORDER_GUEST_CREATE,
                RateLimitFilter.BUCKET_ORDER_AUTH_CREATE,
                RateLimitFilter.BUCKET_ORDER_COD_CONVERT
        );
    }

    @Test
    @DisplayName("SEC-04: POST /api/orders/guest allows 5 requests per 10 minutes per IP and blocks 6th with 429 + Retry-After")
    void testOrderGuestCreateRateLimiting() throws ServletException, IOException {
        AtomicLong fakeClock = new AtomicLong(10_000_000L);
        RateLimitFilter filter = new RateLimitFilter(
                new ClientIpResolver(TRUSTED_PROXIES), new CaffeineRateLimitStore(), 50_000L, fakeClock::get);
        String clientIp = "198.51.100.10";

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/orders/guest");
            req.setRemoteAddr(clientIp);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(res.getHeader("X-RateLimit-Limit")).isEqualTo("5");
            assertThat(res.getHeader("X-RateLimit-Remaining")).isEqualTo(String.valueOf(4 - i));
        }

        // 6th request within 10-minute window must be blocked with 429
        fakeClock.addAndGet(120_000L); // 2 minutes elapsed -> 480s remaining
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/orders/guest");
        blockedReq.setRemoteAddr(clientIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isEqualTo("480");
        assertThat(blockedRes.getHeader("X-RateLimit-Limit")).isEqualTo("5");
        assertThat(blockedRes.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
        assertThat(blockedRes.getContentAsString()).contains("Too Many Requests");
        assertThat(blockedRes.getContentAsString()).contains("/api/orders/guest");
        assertThat(blockedRes.getContentAsString()).contains("timestamp");
        verify(filterChain, times(5)).doFilter(any(), any());

        // After full 10-minute window elapses, counter resets
        fakeClock.addAndGet(480_000L);
        MockHttpServletRequest resetReq = new MockHttpServletRequest("POST", "/api/orders/guest");
        resetReq.setRemoteAddr(clientIp);
        MockHttpServletResponse resetRes = new MockHttpServletResponse();
        filter.doFilter(resetReq, resetRes, filterChain);
        assertThat(resetRes.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("SEC-04: POST /api/orders allows 15 requests per 10 minutes per IP (CGNAT friendly) and blocks 16th")
    void testOrderAuthCreateIpRateLimiting() throws ServletException, IOException {
        String cgnatIp = "197.55.10.1";

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/orders");
            req.setRemoteAddr(cgnatIp);
            MockHttpServletResponse res = new MockHttpServletResponse();
            rateLimitFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(res.getHeader("X-RateLimit-Limit")).isEqualTo("15");
            assertThat(res.getHeader("X-RateLimit-Remaining")).isEqualTo(String.valueOf(14 - i));
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/orders");
        blockedReq.setRemoteAddr(cgnatIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
        assertThat(Long.parseLong(blockedRes.getHeader("Retry-After"))).isGreaterThan(0L);
        assertThat(blockedRes.getHeader("X-RateLimit-Limit")).isEqualTo("15");
        assertThat(blockedRes.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
    }

    @Test
    @DisplayName("SEC-04: POST /api/orders/convert-to-cod allows 10 requests per 10 minutes per IP and blocks 11th")
    void testOrderCodConvertRateLimiting() throws ServletException, IOException {
        String clientIp = "198.51.100.20";

        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/orders/convert-to-cod");
            req.setRemoteAddr(clientIp);
            MockHttpServletResponse res = new MockHttpServletResponse();
            rateLimitFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(res.getHeader("X-RateLimit-Limit")).isEqualTo("10");
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/orders/convert-to-cod");
        blockedReq.setRemoteAddr(clientIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
        assertThat(blockedRes.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
    }

    @Test
    @DisplayName("SEC-04: GET /api/orders/my-orders and GET /api/orders/{orderNumber} are NOT matched by checkout buckets")
    void testOrderReadEndpointsNotMatchedByCheckoutBuckets() throws ServletException, IOException {
        String clientIp = "198.51.100.30";

        // Exhaust guest and auth checkout IP buckets completely for this IP
        for (int i = 0; i < 6; i++) {
            MockHttpServletRequest guestReq = new MockHttpServletRequest("POST", "/api/orders/guest");
            guestReq.setRemoteAddr(clientIp);
            rateLimitFilter.doFilter(guestReq, new MockHttpServletResponse(), filterChain);
        }
        for (int i = 0; i < 16; i++) {
            MockHttpServletRequest authReq = new MockHttpServletRequest("POST", "/api/orders");
            authReq.setRemoteAddr(clientIp);
            rateLimitFilter.doFilter(authReq, new MockHttpServletResponse(), filterChain);
        }

        // Read endpoints on the exact same IP must not be matched or throttled
        MockHttpServletRequest myOrdersReq = new MockHttpServletRequest("GET", "/api/orders/my-orders");
        myOrdersReq.setRemoteAddr(clientIp);
        MockHttpServletResponse myOrdersRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(myOrdersReq, myOrdersRes, filterChain);
        assertThat(myOrdersRes.getStatus()).isEqualTo(200);
        assertThat(myOrdersRes.getHeader("X-RateLimit-Limit")).isNull();
        verify(filterChain, times(1)).doFilter(myOrdersReq, myOrdersRes);

        MockHttpServletRequest orderDetailReq = new MockHttpServletRequest("GET", "/api/orders/VAR-20261201-0001");
        orderDetailReq.setRemoteAddr(clientIp);
        MockHttpServletResponse orderDetailRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(orderDetailReq, orderDetailRes, filterChain);
        assertThat(orderDetailRes.getStatus()).isEqualTo(200);
        assertThat(orderDetailRes.getHeader("X-RateLimit-Limit")).isNull();
        verify(filterChain, times(1)).doFilter(orderDetailReq, orderDetailRes);

        MockHttpServletRequest getOrdersRootReq = new MockHttpServletRequest("GET", "/api/orders");
        getOrdersRootReq.setRemoteAddr(clientIp);
        MockHttpServletResponse getOrdersRootRes = new MockHttpServletResponse();
        rateLimitFilter.doFilter(getOrdersRootReq, getOrdersRootRes, filterChain);
        assertThat(getOrdersRootRes.getStatus()).isEqualTo(200);
        assertThat(getOrdersRootRes.getHeader("X-RateLimit-Limit")).isNull();
        verify(filterChain, times(1)).doFilter(getOrdersRootReq, getOrdersRootRes);
    }

    @Test
    @DisplayName("SEC-04 Unit: OrderCheckoutThrottleFilter normalizes Egyptian phone variants (010, +20, 0020) and blocks 4th request")
    void testCheckoutThrottleFilterPhoneNormalization() throws ServletException, IOException {
        OrderCheckoutThrottleFilter throttleFilter = new OrderCheckoutThrottleFilter(new CaffeineRateLimitStore());
        FilterChain passThrough = mock(FilterChain.class);

        String[] phoneVariants = {"01012345678", "+201012345678", "00201012345678"};
        for (String phone : phoneVariants) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/orders/guest");
            req.setContentType("application/json");
            req.setContent(("{\"customerPhone\":\"" + phone + "\",\"customerName\":\"Test\"}").getBytes(StandardCharsets.UTF_8));
            MockHttpServletResponse res = new MockHttpServletResponse();
            throttleFilter.doFilter(req, res, passThrough);
            assertThat(res.getStatus()).isEqualTo(200);
        }
        verify(passThrough, times(3)).doFilter(any(), any());

        // 4th request with spaced/international format resolves to same normalized 01012345678 -> 429
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/orders/guest");
        blockedReq.setContentType("application/json");
        blockedReq.setContent("{\"customerPhone\":\"+20 10-1234-5678\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        throttleFilter.doFilter(blockedReq, blockedRes, passThrough);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
        assertThat(blockedRes.getContentAsString()).contains("Too Many Requests");
        verify(passThrough, times(3)).doFilter(any(), any());
    }

    @Test
    @DisplayName("SEC-04 Unit: OrderCheckoutThrottleFilter ignores AnonymousAuthenticationToken and passes >64KB body intact without OOM")
    void testCheckoutThrottleFilterAnonymousAndOversizedBody() throws ServletException, IOException {
        OrderCheckoutThrottleFilter throttleFilter = new OrderCheckoutThrottleFilter(new CaffeineRateLimitStore());

        // AnonymousAuthenticationToken on POST /api/orders must NOT be throttled by user bucket
        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken("key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
        for (int i = 0; i < 6; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/orders");
            MockHttpServletResponse res = new MockHttpServletResponse();
            throttleFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }
        SecurityContextHolder.clearContext();

        // Authenticated user is throttled after 5 requests
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user1@varellion.com", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/orders");
            MockHttpServletResponse res = new MockHttpServletResponse();
            throttleFilter.doFilter(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest blockedAuth = new MockHttpServletRequest("POST", "/api/orders");
        MockHttpServletResponse blockedAuthRes = new MockHttpServletResponse();
        throttleFilter.doFilter(blockedAuth, blockedAuthRes, filterChain);
        assertThat(blockedAuthRes.getStatus()).isEqualTo(429);
        assertThat(blockedAuthRes.getHeader("Retry-After")).isNotBlank();
        SecurityContextHolder.clearContext();

        // >64KB chunked body (unknown content length) passes through intact without OOM
        byte[] largePayload = ("{\"customerPhone\":\"01099887766\",\"notes\":\"" + "X".repeat(70_000) + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest largeReq = new MockHttpServletRequest("POST", "/api/orders/guest") {
            @Override
            public long getContentLengthLong() {
                return -1L; // Simulate chunked encoding with unknown Content-Length
            }
        };
        largeReq.setContent(largePayload);
        MockHttpServletResponse largeRes = new MockHttpServletResponse();
        final byte[][] downstreamRead = new byte[1][];
        FilterChain capturingChain = (req, res) -> downstreamRead[0] = req.getInputStream().readAllBytes();

        throttleFilter.doFilter(largeReq, largeRes, capturingChain);
        assertThat(largeRes.getStatus()).isEqualTo(200);
        assertThat(downstreamRead[0]).isEqualTo(largePayload);
    }
}
