# ORD-01: Silent Order Detachment on Expired JWT Remediation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent authenticated customer orders from silently detaching into unlinked guest orders with uncleared carts when a short-lived JWT expires (`ORD-01`) by strictly requiring authentication on `POST /api/orders`, keeping `POST /api/orders/guest` public for guests, and hardening frontend 401 refresh/replay handling.

**Architecture:** Remove `"/api/orders"` from `permitAll()` in `SecurityConfig.java` and enforce non-null `@AuthenticationPrincipal` in `OrderController.createOrder`, so any expired or missing JWT on `POST /api/orders` returns `401 Unauthorized`. On the frontend, ensure `requestApi` guards against infinite 401 replay loops and cleanly replays `POST /orders` with the refreshed token and preserved `Idempotency-Key`, while `CheckoutPage` surfaces a clear Arabic session-expiry message without clearing the cart when refresh fails.

**Tech Stack:** Java 17, Spring Boot 3.3.4, Spring Security, JJWT 0.12.6, JUnit 5, MockMvc (`@SpringBootTest` + `@AutoConfigureMockMvc`) (Backend); Next.js 15, React 19, TypeScript, Vitest, React Testing Library (Frontend).

**Spec:** `VARELLION_AUDIT_REPORT.md` (Finding ORD-01: Silent Order Detachment on Expired JWT)

---

## Global Constraints
- `POST /api/orders/guest`, `POST /api/orders/lookup`, `POST /api/orders/convert-to-cod`, and `GET /api/orders/track` MUST remain publicly accessible (`permitAll()`).
- `POST /api/orders` MUST strictly require authentication (`401 Unauthorized` when JWT is missing, invalid, or expired; `201 Created` when JWT is valid).
- Preserve `Idempotency-Key` header across 401 token-refresh replay on the frontend so a retried order submission remains idempotent.
- Never clear the frontend cart (`clearCart()`) when order submission fails with `401`.
- Maintain all existing passing tests across Backend and Frontend.

## Review Focus
1. Expired JWT sent to `POST /api/orders` through the full Spring Security filter chain (`JwtAuthenticationFilter` + `SecurityConfig` + `JwtAuthenticationEntryPoint`): returns `401 Unauthorized`, never `201 Created`, and never invokes `OrderService.createOrder`.
2. Missing `Authorization` header sent to `POST /api/orders`: returns `401 Unauthorized`.
3. Unauthenticated request sent to `POST /api/orders/guest`: returns `201 Created` and invokes `OrderService.createOrder(null, request)`.
4. Frontend `requestApi` receiving `401` on `POST /orders` (expired access token while refresh cookie is valid): invokes `tokenRefreshHandler`, updates token, and replays `POST /orders` ONCE with the new `Bearer` token and exact same `Idempotency-Key`.
5. Frontend `requestApi` receiving `401` again on the replayed request (or when refresh fails): stops after 1 retry (no infinite loop), calls `onAuthExpiredCallback`, throws `ApiError(401)`, and `CheckoutPage` displays Arabic session-expiry guidance without calling `clearCart()`.

---

## Tasks

### Task 1: Backend Authentication Enforcement on `POST /api/orders`

**Files:**
- Modify: `backend/src/main/java/com/varellion/store/security/config/SecurityConfig.java:64-67`
- Modify: `backend/src/main/java/com/varellion/store/order/controller/OrderController.java:28-45`
- Modify: `backend/src/test/java/com/varellion/store/order/controller/OrderControllerTest.java`
- Create: `backend/src/test/java/com/varellion/store/order/controller/OrderSecurityIntegrationTest.java`

**Interfaces:**
- Consumes: `JwtService`, `CustomUserDetailsService`, `JwtAuthenticationFilter`, `JwtAuthenticationEntryPoint`
- Produces:
  - `SecurityConfig`: `POST /api/orders` removed from `permitAll()`, governed by `.anyRequest().authenticated()`
  - `OrderController.createOrder(...)`: `@PreAuthorize("isAuthenticated()")` + explicit `userDetails == null` -> `BadCredentialsException` guard returning `401`

- [ ] **Step 1: Write failing tests (RED)**
  - In `OrderSecurityIntegrationTest.java` (`@SpringBootTest`, `@AutoConfigureMockMvc`, `@TestPropertySource("classpath:application-test.properties")`, mocking `OrderService` and `UserRepository` / `UserDetailsService`):
    - `postOrders_WithExpiredJwt_Returns401Unauthorized`: generate an expired JWT (or sign with `jwt.secret` and past `exp`) and `POST /api/orders` -> expect `401 Unauthorized`, verify `orderService.createOrder` never called.
    - `postOrders_WithoutAuthHeader_Returns401Unauthorized`: `POST /api/orders` with no `Authorization` header -> expect `401 Unauthorized`.
    - `postOrders_WithValidJwt_Returns201CreatedAndAttachesUsername`: `POST /api/orders` with valid JWT -> expect `201 Created`, verify `orderService.createOrder(eq("customer@varellion.com"), any())`.
    - `postGuestOrders_WithoutAuthHeader_Returns201Created`: `POST /api/orders/guest` without auth -> expect `201 Created`, verify `orderService.createOrder(isNull(), any())`.
  - In `OrderControllerTest.java`:
    - `createOrder_NullPrincipal_Returns401AndNeverCallsService`: override principal resolver to `null` for that request -> expect `401 Unauthorized` and `verifyNoInteractions(orderService)`.
  - Run: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test -Dtest=OrderControllerTest,OrderSecurityIntegrationTest`
  - Expected: FAIL (`201` returned instead of `401`).

- [ ] **Step 2: Implement backend fix (GREEN)**
  - In `SecurityConfig.java:66`: remove `"/api/orders"` from the `permitAll()` matcher, leaving:
    `.requestMatchers(HttpMethod.POST, "/api/orders/guest", "/api/orders/lookup", "/api/orders/convert-to-cod").permitAll()`
  - In `OrderController.java:28-44`:
    - Update Javadoc on `createOrder` to specify authenticated customers only.
    - Add `@PreAuthorize("isAuthenticated()")` and check `if (userDetails == null) { throw new BadCredentialsException("Authentication is required to create a customer order"); }` before `idempotencyService.execute(...)`.

- [ ] **Step 3: Run tests to verify GREEN**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test -Dtest=OrderControllerTest,OrderSecurityIntegrationTest`
  Expected: All tests PASS with 0 failures, 0 errors.

---

### Task 2: Frontend 401 Refresh-Replay Hardening & Checkout Expiry UX

**Files:**
- Modify: `frontend/src/services/api.ts:98-105,175-182,212-267`
- Modify: `frontend/src/app/checkout/page.tsx:1-20,122-130`
- Create: `frontend/src/__tests__/checkout/expired-jwt-checkout.test.tsx`

**Interfaces:**
- Consumes: `ApiError`, `requestApi`, `ordersService.createOrder`
- Produces:
  - `RequestApiOptions._authRetried?: boolean` (internal retry guard preventing infinite 401 refresh loops)
  - `CheckoutContent`: preserves cart and displays Arabic session-expiry message on `ApiError` with status `401`

- [ ] **Step 1: Write failing tests in `frontend/src/__tests__/checkout/expired-jwt-checkout.test.tsx` (RED)**
  - Test 1: When `POST /orders` responds with `401` on initial call (expired token) and `tokenRefreshHandler` resolves `'fresh-jwt-token'`, `ordersService.createOrder` replays `POST /orders` with `Authorization: Bearer fresh-jwt-token` and the identical `Idempotency-Key` header, resolving the created order.
  - Test 2: When BOTH initial `POST /orders` AND replayed `POST /orders` return `401`, `requestApi` executes `/orders` at most twice (never loops infinitely), invokes `onAuthExpired`, and rejects with `ApiError(..., 401)`.
  - Test 3: When `ordersService.createOrder` rejects with `ApiError('Authentication session expired', 401)`, `CheckoutPage` renders the Arabic session-expiry alert (`انتهت صلاحية جلسة تسجيل الدخول`) and NEVER calls `clearCart()`.
  - Run: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npx vitest run src/__tests__/checkout/expired-jwt-checkout.test.tsx`
  - Expected: FAIL on `_authRetried` infinite loop (or >2 fetches) and English raw error / missing Arabic session-expiry message.

- [ ] **Step 2: Implement frontend hardening (GREEN)**
  - In `frontend/src/services/api.ts`:
    - Add `_authRetried?: boolean;` to `RequestApiOptions`, destructure `_authRetried: _hasRetried` before `fetch(...)`, gate the 401 refresh block with `if (!options?.skipAuth && !options?._authRetried && !isAuthRoute)`, check `if (!freshToken) throw new Error('Refresh failed to return an access token')` so `freshToken == null` triggers `onAuthExpiredCallback` cleanly, and pass `_authRetried: true` on the replayed `requestApi` call (and on queued retries).
  - In `frontend/src/app/checkout/page.tsx`:
    - Import `ApiError` from `@/services/api`.
    - In `handleOrderSubmission` catch block: when `err instanceof ApiError && err.status === 401`, set a clear Arabic guidance message (`'انتهت صلاحية جلسة تسجيل الدخول، سلتك ما زالت محفوظة. يمكنك تسجيل الدخول أو إعادة الضغط لإتمام الطلب كزائر.'`), keeping `clearCart()` uncalled.

- [ ] **Step 3: Run tests to verify GREEN**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npx tsc --noEmit && npx vitest run src/__tests__/checkout/expired-jwt-checkout.test.tsx src/__tests__/checkout/guest-checkout.test.tsx src/services/__tests__/api.test.ts`
  Expected: All tests PASS with 0 TS errors.

---

### Task 3: Full Verification Sweep

- [ ] **Step 1: Backend security + order tests**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test -Dtest=OrderControllerTest,OrderSecurityIntegrationTest,GuestOrderLookupControllerTest,OrderServiceTest,IdempotencyServiceTest,AuthServiceTest,AuthControllerTest,JwtAuthenticationFilterTest`
  Expected: 0 failures, 0 errors.

- [ ] **Step 2: Frontend full tests, typecheck, and build**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npx tsc --noEmit && npm test -- --run && npm run build`
  Expected: 0 TS errors, all Vitest files PASS, Next.js build exits 0.
