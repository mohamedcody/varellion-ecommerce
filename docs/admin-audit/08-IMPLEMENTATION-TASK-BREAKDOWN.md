# VARELLION — Implementation Task Breakdown
## Dependency-Aware, Milestone-Gated Execution Plan

> **Auditor Role:** Technical Program Manager & Delivery Lead  
> **Rule:** Bite-sized tasks, explicit dependencies, zero guessing for the implementer.

---

## 🏗️ Phase 1 (Priority P0): Admin Shell & Security Guard
*Prerequisites for all other admin functionality.*

### Task 1.1: Core Admin Guard & Route Security
- **Priority:** `P0 (Security Blocker)`
- **Dependencies:** None.
- **Frontend Files:**
  - Create: `frontend/src/components/auth/AdminGuard.tsx`
  - Modify: `frontend/src/services/api.ts` (Add `/auth/google` to `isAuthRoute`)
- **Backend Files:** None (Backend already enforces `@PreAuthorize("hasRole('ADMIN')")`).
- **Database Impact:** None.
- **Security:** Verifies `user.role === 'ADMIN'`. Redirects non-admin users to `/login?redirect=/admin` or `/403`.
- **Testing:** Unit test `AdminGuard` with guest, user, and admin states.
- **Acceptance Criteria:** A user with `role: USER` is completely blocked from accessing `/admin/**`.

### Task 1.2: Persistent Luxury Admin Shell (Layout & Sidebar)
- **Priority:** `P0`
- **Dependencies:** Task 1.1
- **Frontend Files:**
  - Create: `frontend/src/app/admin/layout.tsx`
  - Create: `frontend/src/components/admin/AdminSidebar.tsx`
  - Create: `frontend/src/components/admin/AdminHeader.tsx`
  - Modify: `frontend/src/app/admin/page.tsx` (Redirect to `/admin/dashboard`)
- **Backend Files:** None.
- **Database Impact:** None.
- **Security:** Session indicator displays authenticated admin's username and role badge.
- **Acceptance Criteria:** Sidebar provides seamless navigation to Dashboard, Orders, Products, Categories, Customers, with responsive mobile drawer support.

---

## 🏷️ Phase 2 (Priority P1): Catalog Management (Products & Categories)

### Task 2.1: Categories Management Service & UI
- **Priority:** `P1`
- **Dependencies:** Task 1.2
- **Frontend Files:**
  - Create: `frontend/src/services/adminCatalog.ts` (Categories API calls)
  - Create: `frontend/src/app/admin/categories/page.tsx`
  - Create: `frontend/src/components/admin/CategoryFormDialog.tsx`
- **Backend APIs:** `GET/POST/PUT/DELETE /api/admin/categories/**`
- **Acceptance Criteria:** Full CRUD operations on product categories; deletion blocked if category contains active products.

### Task 2.2: Products Directory & Listing Table
- **Priority:** `P1`
- **Dependencies:** Task 2.1
- **Frontend Files:**
  - Modify: `frontend/src/services/adminCatalog.ts` (Add product methods)
  - Create: `frontend/src/app/admin/products/page.tsx`
- **Backend APIs:** `GET /api/admin/products`, `PATCH /api/admin/products/{id}/status`
- **Acceptance Criteria:** Paginated products table with category filter, search, stock levels, and instant active status toggle switch.

### Task 2.3: Product Creation & Editing Modal
- **Priority:** `P1`
- **Dependencies:** Task 2.2
- **Frontend Files:**
  - Create: `frontend/src/components/admin/ProductFormDialog.tsx`
- **Backend APIs:** `POST /api/admin/products`, `PUT /api/admin/products/{id}`
- **Acceptance Criteria:** Validated form supporting Arabic/English names, category selection, price (EGP), cost price, SKU, stock quantity, and image URLs. Matches `CreateProductRequest` schema.

---

## 📦 Phase 3 (Priority P1): Order Fulfillment Lifecycle

### Task 3.1: Order Statistics & Advanced Table Filters
- **Priority:** `P1`
- **Dependencies:** Task 1.2
- **Frontend Files:**
  - Create: `frontend/src/components/admin/OrderStatsCards.tsx`
  - Modify: `frontend/src/services/adminOrders.ts` (Add `getOrderStatistics`)
  - Modify: `frontend/src/app/admin/orders/page.tsx`
- **Backend APIs:** `GET /api/admin/orders`, `GET /api/admin/orders/statistics`
- **Acceptance Criteria:** Quick status KPI chips filtering the orders table; human-friendly order search (`VAR-YYYYMMDD-XXXX`).

### Task 3.2: Complete Order Details Page & Lifecycle Actions
- **Priority:** `P1`
- **Dependencies:** Task 3.1
- **Frontend Files:**
  - Create: `frontend/src/app/admin/orders/[orderNumber]/page.tsx`
  - Create: `frontend/src/components/admin/EditDeliveryAddressDialog.tsx`
- **Backend APIs:** `GET /api/admin/orders/{orderNumber}`, `PUT /status`, `PATCH /notes`, `PATCH /delivery-address`
- **Acceptance Criteria:** Detailed view of customer information, items table, financial breakdown, permitted state transition buttons, and internal admin notes box.

---

## 👥 Phase 4 (Priority P2): Customer Oversight & CRM

### Task 4.1: Customer Directory & Spend Summary
- **Priority:** `P2`
- **Dependencies:** Task 1.2
- **Frontend Files:**
  - Create: `frontend/src/services/adminCustomers.ts`
  - Modify: `frontend/src/app/admin/customers/page.tsx`
- **Backend APIs:** `GET /api/admin/customers`, `PATCH /api/admin/customers/{id}/status`
- **Acceptance Criteria:** Searchable customer table with order count, total spent (EGP), and account status toggle.

### Task 4.2: Customer Profile & Order History View
- **Priority:** `P2`
- **Dependencies:** Task 4.1
- **Frontend Files:**
  - Create: `frontend/src/app/admin/customers/[customerId]/page.tsx`
- **Backend APIs:** `GET /api/admin/customers/{id}`, `GET /api/admin/customers/{id}/orders`
- **Acceptance Criteria:** Detailed customer view displaying saved address, metrics, and complete order history.

---

## 📊 Phase 5 (Priority P2): Executive Analytics Dashboard

### Task 5.1: High-Fidelity Executive KPI Cards & Quick Actions
- **Priority:** `P2`
- **Dependencies:** Tasks 2.2, 3.1
- **Frontend Files:**
  - Create: `frontend/src/services/adminDashboard.ts`
  - Modify: `frontend/src/app/admin/dashboard/page.tsx`
- **Backend APIs:** `GET /api/admin/dashboard/summary`
- **Acceptance Criteria:** Real-time KPI figures (Total Orders, Total Revenue EGP, Customers, Low Stock alerts) formatted in Cinzel typography.

### Task 5.2: Interactive Sales Timeline Chart & Low Stock Alert
- **Priority:** `P2`
- **Dependencies:** Task 5.1
- **Frontend Files:**
  - Create: `frontend/src/components/admin/SalesTimelineChart.tsx`
  - Create: `frontend/src/components/admin/LowStockAlertTable.tsx`
- **Backend APIs:** `GET /api/admin/dashboard/sales-analytics?days=30`
- **Acceptance Criteria:** Responsive SVG/Recharts timeline showing revenue and order count trends with 7/30/90 days selector.
