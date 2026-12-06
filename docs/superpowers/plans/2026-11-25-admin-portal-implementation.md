# VARELLION Admin Portal Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a production-ready, luxury-styled, and backend-compatible administration portal for VARELLION covering Catalog, Orders, Customers, and Executive Analytics.

**Architecture:** Next.js 15 App Router client-side administration interface communicating via stateless Bearer JWT and HttpOnly refresh cookies with existing Spring Boot 3.3.4 REST endpoints (`/api/admin/**`). Enforces strict client-side role verification (`AdminGuard`) in addition to backend `@PreAuthorize("hasRole('ADMIN')")`.

**Tech Stack:** Next.js 15, React 19, TypeScript (Strict), Tailwind CSS v4, Lucide React, Spring Boot 3.3.4, PostgreSQL (Supabase).

**Spec:** [`docs/admin-audit/00-FINAL-MASTER-ADMIN-ROADMAP.md`](file:///home/mohamed-saad/Desktop/BRAND/docs/admin-audit/00-FINAL-MASTER-ADMIN-ROADMAP.md)

---

## Global Constraints

- Backend is the sole authority for prices, shipping fees, stock balances, and order statuses.
- Zero breaking changes to existing customer-facing storefront code.
- Do NOT introduce multi-attribute product variant tables; catalog products are strictly flat with unique SKU and direct stock balances.
- All requests to `/api/admin/**` must send `credentials: 'include'` and include `Authorization: Bearer <accessToken>`.
- All monetary values must be formatted in Egyptian Pounds (`EGP` / `ج.م`) with `Cinzel` font for figures.
- Order status lifecycle must strictly follow the 10-state machine defined in `OrderStatus.java`.
- Non-admin users (`role: USER`) must be completely blocked from accessing `/admin/**`.

---

## Review Focus

1. **Non-Admin Route Hijacking:** A logged-in customer manually typing `/admin/orders` into the browser must be intercepted immediately by `AdminGuard` before any admin component renders or calls protected APIs.
2. **Infinite Token Refresh on 401:** Ensure `/auth/google` is included in `api.ts` `isAuthRoute` check to prevent infinite refresh retry loops on 401 token errors.
3. **Product Inventory Payload Validation:** Product creation payloads must reject negative prices, negative stock, and invalid SKU characters before submission.
4. **Invalid Order Status Transition Handling:** When an order is in a terminal status (`DELIVERED`, `CANCELLED`), status action buttons must be disabled or hidden to prevent backend 422 errors.
5. **Chart Empty State on New Tenant:** If `GET /api/admin/dashboard/sales-analytics` returns zero timeline points, the chart component must render a clean empty message rather than crashing on undefined array access.

---

## Tasks

### Task 1: Admin Security Guard & API Interceptor Hardening

**Files:**
- Create: `frontend/src/components/auth/AdminGuard.tsx`
- Modify: `frontend/src/services/api.ts:200-210`
- Test: `frontend/src/__tests__/auth/AdminGuard.test.tsx`

**Interfaces:**
- Consumes: `useAuth()` from `frontend/src/context/AuthContext.tsx`
- Produces: `<AdminGuard>{children}</AdminGuard>` protecting admin routes

- [ ] **Step 1: Write the failing unit test for `AdminGuard`**

```typescript
// frontend/src/__tests__/auth/AdminGuard.test.tsx
import { render, screen } from '@testing-library/react';
import { describe, it, expect, vi } from 'vitest';
import { AdminGuard } from '@/components/auth/AdminGuard';
import * as AuthContext from '@/context/AuthContext';

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
}));

describe('AdminGuard', () => {
  it('blocks non-admin users and shows access denied message', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { email: 'user@test.com', username: 'user1', role: 'USER' },
      isAuthenticated: true,
      isLoading: false,
      accessToken: 'token',
      login: vi.fn(),
      register: vi.fn(),
      loginWithGoogle: vi.fn(),
      logout: vi.fn(),
    });

    render(
      <AdminGuard>
        <div data-testid="admin-content">Secret Admin Area</div>
      </AdminGuard>
    );

    expect(screen.queryByTestId('admin-content')).toBeNull();
    expect(screen.getByText(/غير مصرح لك بالدخول/i)).toBeDefined();
  });
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/auth/AdminGuard.test.tsx`  
Expected: FAIL ("Cannot find module '@/components/auth/AdminGuard'")

- [ ] **Step 3: Implement `AdminGuard.tsx` and fix `isAuthRoute` in `api.ts`**

In `frontend/src/components/auth/AdminGuard.tsx`:
- Inspect `useAuth()`. If `isLoading`, render luxury skeleton pulse.
- If `!isAuthenticated`, redirect to `/login?redirect=/admin`.
- If `user?.role !== 'ADMIN'`, render luxurious `403 Access Denied` card with "Return to Store" CTA.
- If `user?.role === 'ADMIN'`, render `{children}`.

In `frontend/src/services/api.ts`:
- Add `endpoint.includes('/auth/google')` to `isAuthRoute` condition.

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/auth/AdminGuard.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/auth/AdminGuard.tsx frontend/src/services/api.ts frontend/src/__tests__/auth/AdminGuard.test.tsx
git commit -m "feat(security): implement strict AdminGuard and patch api auth route filter"
```

---

### Task 2: Persistent Luxury Admin Shell (Layout & Navigation)

**Files:**
- Create: `frontend/src/components/admin/AdminSidebar.tsx`
- Create: `frontend/src/components/admin/AdminHeader.tsx`
- Create: `frontend/src/app/admin/layout.tsx`
- Modify: `frontend/src/app/admin/page.tsx`
- Test: `frontend/src/__tests__/admin/AdminLayout.test.tsx`

**Interfaces:**
- Consumes: `<AdminGuard>` from Task 1, `usePathname()` from Next.js
- Produces: Unified layout for all `/admin/**` sub-routes

- [ ] **Step 1: Write test for AdminLayout rendering navigation links**

```typescript
// frontend/src/__tests__/admin/AdminLayout.test.tsx
import { render, screen } from '@testing-library/react';
import { describe, it, expect, vi } from 'vitest';
import AdminLayout from '@/app/admin/layout';

vi.mock('@/components/auth/AdminGuard', () => ({
  AdminGuard: ({ children }: { children: React.ReactNode }) => <div>{children}</div>,
}));

vi.mock('next/navigation', () => ({
  usePathname: () => '/admin/orders',
  useRouter: () => ({ push: vi.fn() }),
}));

describe('AdminLayout', () => {
  it('renders persistent navigation links for all domains', () => {
    render(
      <AdminLayout>
        <div>Content</div>
      </AdminLayout>
    );

    expect(screen.getByRole('link', { name: /الطلبات/i })).toBeDefined();
    expect(screen.getByRole('link', { name: /المنتجات/i })).toBeDefined();
    expect(screen.getByRole('link', { name: /التصنيفات/i })).toBeDefined();
    expect(screen.getByRole('link', { name: /العملاء/i })).toBeDefined();
  });
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/AdminLayout.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement `AdminSidebar.tsx`, `AdminHeader.tsx`, and `layout.tsx`**

Implement Obsidian `#090A0C` background, brushed gold `#876725` active borders, fixed 260px desktop sidebar, mobile drawer overlay with hamburger trigger, and admin breadcrumbs.

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/AdminLayout.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/admin/AdminSidebar.tsx frontend/src/components/admin/AdminHeader.tsx frontend/src/app/admin/layout.tsx frontend/src/app/admin/page.tsx frontend/src/__tests__/admin/AdminLayout.test.tsx
git commit -m "feat(admin): create persistent luxury admin layout and sidebar"
```

---

### Task 3: Categories Management Domain

**Files:**
- Create: `frontend/src/services/adminCatalog.ts`
- Create: `frontend/src/app/admin/categories/page.tsx`
- Create: `frontend/src/components/admin/CategoryFormDialog.tsx`
- Test: `frontend/src/__tests__/admin/Categories.test.tsx`

**Interfaces:**
- Consumes: `/api/admin/categories` endpoints via `requestApi()`
- Produces: Full category listing, create, edit, status toggle, and delete functionality

- [ ] **Step 1: Write test for CategoryFormDialog submission**

Test category creation form triggers `POST /api/admin/categories` with valid `{ nameAr, nameEn, slug, isActive }`.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/Categories.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement `adminCatalog.ts` (category methods) and Categories Page**

Implement category table with product count badges, slug display, active status switch, and modal dialog.

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/Categories.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/services/adminCatalog.ts frontend/src/app/admin/categories/page.tsx frontend/src/components/admin/CategoryFormDialog.tsx frontend/src/__tests__/admin/Categories.test.tsx
git commit -m "feat(catalog): implement administrative categories management CRUD"
```

---

### Task 4: Commercial Products Directory & Status Toggle

**Files:**
- Modify: `frontend/src/services/adminCatalog.ts` (Add products API methods)
- Create: `frontend/src/app/admin/products/page.tsx`
- Test: `frontend/src/__tests__/admin/ProductsList.test.tsx`

**Interfaces:**
- Consumes: `GET /api/admin/products`, `PATCH /api/admin/products/{id}/status`, `DELETE /api/admin/products/{id}`
- Produces: Paginated products table with stock indicators and active status toggle

- [ ] **Step 1: Write test for product status toggle**

Verify that clicking the switch on a product calls `PATCH /api/admin/products/{id}/status` with `{ isActive: false }`.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/ProductsList.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement Products Page with pagination, search, category filter, and delete modal**

Implement thumbnail preview, SKU copy button, stock badges (<5 yellow, 0 red, >5 green), price in EGP, and status toggle.

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/ProductsList.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/services/adminCatalog.ts frontend/src/app/admin/products/page.tsx frontend/src/__tests__/admin/ProductsList.test.tsx
git commit -m "feat(catalog): implement products directory table and quick status toggle"
```

---

### Task 5: Product Create & Edit Modal Form

**Files:**
- Create: `frontend/src/components/admin/ProductFormDialog.tsx`
- Modify: `frontend/src/app/admin/products/page.tsx`
- Test: `frontend/src/__tests__/admin/ProductFormDialog.test.tsx`

**Interfaces:**
- Consumes: `CreateProductRequest` & `UpdateProductRequest` schemas
- Produces: Modal form for creating and updating products with image URLs and inventory balances

- [ ] **Step 1: Write test validating price and SKU constraints**

Assert form blocks submission if `price < 0` or `sku` contains spaces.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/ProductFormDialog.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement `ProductFormDialog.tsx`**

Fields: `nameAr`, `nameEn`, `categoryId`, `price`, `costPrice`, `stockQuantity`, `sku`, `descriptionAr`, `descriptionEn`, `images` list with main image toggle.

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/ProductFormDialog.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/admin/ProductFormDialog.tsx frontend/src/app/admin/products/page.tsx frontend/src/__tests__/admin/ProductFormDialog.test.tsx
git commit -m "feat(catalog): implement validated product creation and editing dialog"
```

---

### Task 6: Order Statistics & Enhanced Orders Table

**Files:**
- Create: `frontend/src/components/admin/OrderStatsCards.tsx`
- Modify: `frontend/src/services/adminOrders.ts` (Add `getOrderStatistics`)
- Modify: `frontend/src/app/admin/orders/page.tsx`
- Test: `frontend/src/__tests__/admin/OrderStats.test.tsx`

**Interfaces:**
- Consumes: `GET /api/admin/orders/statistics`, `GET /api/admin/orders`
- Produces: Interactive KPI chips filtering orders table by status

- [ ] **Step 1: Write test for clicking status card applying table filter**

Verify clicking "طلبات قيد المراجعة" filters table with `status=PENDING_CUSTOMER_CONFIRMATION`.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/OrderStats.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement `OrderStatsCards.tsx` and integrate into `orders/page.tsx`**

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/OrderStats.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/admin/OrderStatsCards.tsx frontend/src/services/adminOrders.ts frontend/src/app/admin/orders/page.tsx frontend/src/__tests__/admin/OrderStats.test.tsx
git commit -m "feat(orders): add live status statistic cards and enhanced order search"
```

---

### Task 7: Full Order Details Page & Delivery/Notes Management

**Files:**
- Create: `frontend/src/app/admin/orders/[orderNumber]/page.tsx`
- Create: `frontend/src/components/admin/EditDeliveryAddressDialog.tsx`
- Test: `frontend/src/__tests__/admin/OrderDetail.test.tsx`

**Interfaces:**
- Consumes: `GET /api/admin/orders/{orderNumber}`, `PUT /status`, `PATCH /notes`, `PATCH /delivery-address`
- Produces: Dedicated order inspection view with customer card, items table, and permitted transition buttons

- [ ] **Step 1: Write test for permitted status transitions**

Assert that for a `DELIVERED` order, transition buttons are disabled.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/OrderDetail.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement Order Details Page and Edit Delivery Address Modal**

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/OrderDetail.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/app/admin/orders/[orderNumber]/page.tsx frontend/src/components/admin/EditDeliveryAddressDialog.tsx frontend/src/__tests__/admin/OrderDetail.test.tsx
git commit -m "feat(orders): implement full order details page with delivery and notes editor"
```

---

### Task 8: Customer Oversight Directory & Status Management

**Files:**
- Create: `frontend/src/services/adminCustomers.ts`
- Modify: `frontend/src/app/admin/customers/page.tsx`
- Test: `frontend/src/__tests__/admin/CustomersList.test.tsx`

**Interfaces:**
- Consumes: `GET /api/admin/customers`, `PATCH /api/admin/customers/{id}/status`
- Produces: Searchable customer table with lifetime spend and active status switch

- [ ] **Step 1: Write test for customer search query param propagation**

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/CustomersList.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement `adminCustomers.ts` and refactor `customers/page.tsx`**

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/CustomersList.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/services/adminCustomers.ts frontend/src/app/admin/customers/page.tsx frontend/src/__tests__/admin/CustomersList.test.tsx
git commit -m "feat(customers): implement customer directory with spend analytics"
```

---

### Task 9: Customer Profile View & Historical Orders Timeline

**Files:**
- Create: `frontend/src/app/admin/customers/[customerId]/page.tsx`
- Test: `frontend/src/__tests__/admin/CustomerDetail.test.tsx`

**Interfaces:**
- Consumes: `GET /api/admin/customers/{id}`, `GET /api/admin/customers/{id}/orders`
- Produces: Dedicated customer profile displaying contact details, saved address, and order history table

- [ ] **Step 1: Write test rendering customer order history table**

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/CustomerDetail.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement Customer Details Page**

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/CustomerDetail.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/app/admin/customers/[customerId]/page.tsx frontend/src/__tests__/admin/CustomerDetail.test.tsx
git commit -m "feat(customers): implement customer details view with complete order history"
```

---

### Task 10: Executive Analytics & Upgraded Dashboard

**Files:**
- Create: `frontend/src/services/adminDashboard.ts`
- Create: `frontend/src/components/admin/SalesTimelineChart.tsx`
- Create: `frontend/src/components/admin/LowStockAlertTable.tsx`
- Modify: `frontend/src/app/admin/dashboard/page.tsx`
- Test: `frontend/src/__tests__/admin/Dashboard.test.tsx`

**Interfaces:**
- Consumes: `GET /api/admin/dashboard/summary`, `GET /api/admin/dashboard/sales-analytics`
- Produces: High-fidelity executive dashboard with real-time KPI cards, daily sales trendline, and low-stock warning table

- [ ] **Step 1: Write test for dashboard handling zero sales gracefully**

Assert that empty timeline array does not crash chart and renders empty state notification.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd frontend && npm test -- src/__tests__/admin/Dashboard.test.tsx`  
Expected: FAIL

- [ ] **Step 3: Implement Dashboard components and refactor `dashboard/page.tsx`**

Integrate Cinzel typography for EGP figures, responsive SVG/Recharts sales chart with 7/30/90 days selector, and low-stock product alerts linking directly to product editor.

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- src/__tests__/admin/Dashboard.test.tsx`  
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add frontend/src/services/adminDashboard.ts frontend/src/components/admin/SalesTimelineChart.tsx frontend/src/components/admin/LowStockAlertTable.tsx frontend/src/app/admin/dashboard/page.tsx frontend/src/__tests__/admin/Dashboard.test.tsx
git commit -m "feat(dashboard): implement executive analytics dashboard with sales trendline"
```

---

## Final Verification Command

Upon completing all tasks:
```bash
cd frontend && npm run type-check && npm run build && npm test
```
Expected: Zero TypeScript errors, build succeeds, all test suites PASS.
