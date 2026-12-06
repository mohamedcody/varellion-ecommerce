# CRO-01: Guest Checkout & Removal of Login Wall Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enable seamless Guest Checkout by removing the blocking `<AuthGuard>` on `/checkout` and ensuring guest order submission routes cleanly to the backend guest endpoint without forcing login.

**Architecture:** Remove `<AuthGuard>` wrapper from `frontend/src/app/checkout/page.tsx`. Enhance `ordersService.createOrder` to dynamically route to `POST /api/orders` for authenticated users and `POST /api/orders/guest` for unauthenticated guests while keeping complete idempotency and phone normalization. Update success/tracking linkage for guests.

**Tech Stack:** Next.js 15 (App Router), React 19, TypeScript, Vitest, React Testing Library, Tailwind CSS.

**Spec:** `VARELLION_AUDIT_REPORT.md` (Finding CRO-01: Forced Login Wall on Checkout Blocking Guest Orders)

---

## Global Constraints
- Preserve full existing form validation (`CheckoutFormValues`: Egyptian 11-digit phone normalization, governorate selection, address).
- Maintain 100% backward compatibility for authenticated customer checkouts (`/api/orders`).
- Support both Cash on Delivery (COD) and Online Card Payment (Paymob).
- Ensure all 192 existing Vitest tests continue to pass with zero regressions.

## Review Focus
1. Unauthenticated visitor visits `/checkout` with items in cart: Renders shipping form immediately, never redirects to `/login`.
2. Unauthenticated visitor visits `/checkout` with empty cart: Renders empty cart fallback view with link to catalog, never redirects to `/login`.
3. Guest order submission: Sends order request with normalized Egyptian phone to `POST /api/orders/guest` without authorization token.
4. Authenticated order submission: Sends order request with `Authorization: Bearer <token>` to `POST /api/orders`.
5. Post-checkout tracking: Guest order confirmation allows direct tracking lookup using order number and phone without requiring login.

---

## Tasks

### Task 1: Un-guard `/checkout` Route & Implement Guest Order Service Routing

**Files:**
- Modify: `frontend/src/app/checkout/page.tsx:275-286`
- Modify: `frontend/src/services/orders.ts:38-66`
- Test: `frontend/src/__tests__/checkout/guest-checkout.test.tsx`

**Interfaces:**
- Consumes: `useAuth() -> { isAuthenticated, user }` from `frontend/src/context/AuthContext`
- Consumes: `CreateOrderRequest`, `Order`, `PlaceOrderParams` from `frontend/src/types`
- Produces: `ordersService.createOrder(params: PlaceOrderParams): Promise<Order>` (routing to `/orders` when authenticated or `/orders/guest` when guest)

- [ ] **Step 1: Write failing test in `frontend/src/__tests__/checkout/guest-checkout.test.tsx`**
```typescript
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import CheckoutPage from '@/app/checkout/page';

// Verify that rendering CheckoutPage does not wrap in AuthGuard that redirects to /login when unauthenticated
```

- [ ] **Step 2: Run test to verify it fails**
Run: `cd frontend && npx vitest run src/__tests__/checkout/guest-checkout.test.tsx`
Expected: FAIL if `<AuthGuard>` is still present or if unauthenticated checkout is blocked.

- [ ] **Step 3: Implement Guest Checkout in `frontend/src/app/checkout/page.tsx` & `frontend/src/services/orders.ts`**
1. In `frontend/src/app/checkout/page.tsx`: Remove `<AuthGuard>` wrapper from `export default function CheckoutPage()`, returning `<CheckoutContent />` directly.
2. In `frontend/src/services/orders.ts`: In `createOrder`, check if user is authenticated (or if access token exists); if token is absent, route to `/orders/guest`, otherwise route to `/orders`.

- [ ] **Step 4: Run test to verify it passes**
Run: `cd frontend && npx vitest run src/__tests__/checkout/guest-checkout.test.tsx`
Expected: PASS

- [ ] **Step 5: Commit changes**
```bash
git add frontend/src/app/checkout/page.tsx frontend/src/services/orders.ts frontend/src/__tests__/checkout/guest-checkout.test.tsx
git commit -m "fix(checkout): remove AuthGuard and enable guest order submission (CRO-01)"
```

---

### Task 2: Verify Guest Order Flow & Direct Order Tracking

**Files:**
- Modify: `frontend/src/app/checkout/success/page.tsx` (if needed for guest tracking clarity)
- Test: `frontend/src/__tests__/checkout/guest-order-flow.test.tsx`

**Interfaces:**
- Consumes: `orderNumber`, `customerPhone` from session or URL params
- Produces: Accessible guest tracking action linking to `/track-order?orderNumber=${num}&phone=${phone}`

- [ ] **Step 1: Write integration test for Guest Order Submission & Success Tracking**
```typescript
// Test that guest submitting checkout form receives order confirmation and direct tracking link
```

- [ ] **Step 2: Run test to verify behavior**
Run: `cd frontend && npx vitest run src/__tests__/checkout/guest-order-flow.test.tsx`

- [ ] **Step 3: Implement any required enhancements in `frontend/src/app/checkout/success/page.tsx`**
Ensure guest customers see a clear CTA to track their order without needing an account.

- [ ] **Step 4: Run test to verify it passes**
Run: `cd frontend && npx vitest run src/__tests__/checkout/guest-order-flow.test.tsx`
Expected: PASS

- [ ] **Step 5: Commit changes**
```bash
git add frontend/src/app/checkout/success/page.tsx frontend/src/__tests__/checkout/guest-order-flow.test.tsx
git commit -m "feat(checkout): verify guest order confirmation and direct tracking"
```

---

### Task 3: Full Regression Sweep

**Files:**
- Test: All frontend test suites

- [ ] **Step 1: Run complete Vitest suite**
Run: `cd frontend && npm test -- --run`
Expected: All test suites (now 34+ suites, ~200 tests) PASS.

- [ ] **Step 2: Verify TypeScript compilation**
Run: `cd frontend && npx tsc --noEmit`
Expected: 0 errors.
