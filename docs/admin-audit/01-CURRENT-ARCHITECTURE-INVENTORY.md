# VARELLION — Current Architecture Inventory
## Verified Technical Baseline & Repository Mapping

> **Audit Date:** November 2026  
> **Status:** 100% VERIFIED AGAINST CODEBASE  
> **Rule:** Every assertion is backed by an actual file reference in the repository.

---

## 1. Application Overview & Context

VARELLION is a luxury men's leather goods and smart accessories brand operating in Egypt. The platform utilizes a decoupled, modern architecture:
- **Frontend:** Next.js 15 (App Router), React 19, TypeScript (Strict), Tailwind CSS, Lucide React. Located at [`frontend/`](file:///home/mohamed-saad/Desktop/BRAND/frontend).
- **Backend:** Spring Boot 3.3.4, Java 21, Spring Security 6, Spring Data JPA, PostgreSQL (Supabase pooler). Located at [`backend/`](file:///home/mohamed-saad/Desktop/BRAND/backend).
- **Database:** PostgreSQL 17 hosted on AWS eu-west-1 (Supabase), managed via Flyway migrations `V1` through `V13`.

---

## 2. Frontend Architecture Inventory

### 2.1 Routing & Directory Layout
```
frontend/src/app/
├── (auth)/
│   ├── login/page.tsx               # Customer & Admin login page
│   └── register/page.tsx            # Customer self-registration
├── admin/
│   ├── page.tsx                     # Admin root (currently empty stub)
│   ├── dashboard/page.tsx           # Basic summary KPI cards
│   ├── orders/page.tsx              # Orders table with status update modal
│   └── customers/page.tsx           # Basic customer list table
├── layout.tsx                       # Global root layout with Tajawal & Cinzel fonts
├── page.tsx                         # Storefront home page
└── ...
```

### 2.2 Existing Admin Frontend Code
- **Dashboard:** [`frontend/src/app/admin/dashboard/page.tsx`](file:///home/mohamed-saad/Desktop/BRAND/frontend/src/app/admin/dashboard/page.tsx). Fetches `GET /api/admin/dashboard/summary`. Shows 4 simple cards. Contains no timeline chart or low-stock alerts.
- **Orders:** [`frontend/src/app/admin/orders/page.tsx`](file:///home/mohamed-saad/Desktop/BRAND/frontend/src/app/admin/orders/page.tsx). Fetches `GET /api/admin/orders`. Implements pagination, status filtering, and an `OrderStatusUpdateDialog`.
- **Customers:** [`frontend/src/app/admin/customers/page.tsx`](file:///home/mohamed-saad/Desktop/BRAND/frontend/src/app/admin/customers/page.tsx). Fetches `GET /api/admin/customers`.
- **Missing Pages:**
  - **No Admin Layout:** There is NO `frontend/src/app/admin/layout.tsx`. There is no shared sidebar or navigation shell.
  - **No Products Page:** `frontend/src/app/admin/products/` does not exist.
  - **No Categories Page:** `frontend/src/app/admin/categories/` does not exist.
  - **No Order Details Page:** `frontend/src/app/admin/orders/[orderNumber]/` does not exist.
  - **No Customer Details Page:** `frontend/src/app/admin/customers/[customerId]/` does not exist.

### 2.3 Authentication & Client State
- **Context:** [`frontend/src/context/AuthContext.tsx`](file:///home/mohamed-saad/Desktop/BRAND/frontend/src/context/AuthContext.tsx). Handles `user`, `accessToken`, `login`, `register`, `loginWithGoogle`, and `logout`.
- **API Client:** [`frontend/src/services/api.ts`](file:///home/mohamed-saad/Desktop/BRAND/frontend/src/services/api.ts). Exports `requestApi<T>()`, `resolveApiBaseUrl()`, in-memory token interceptor, and 401 automatic refresh queue.
- **Auth Guard:** [`frontend/src/components/auth/AuthGuard.tsx`](file:///home/mohamed-saad/Desktop/BRAND/frontend/src/components/auth/AuthGuard.tsx). Only checks `isAuthenticated`. **CRITICAL GAP:** It does NOT check `user.role === 'ADMIN'`.

---

## 3. Backend Architecture Inventory

### 3.1 Package Structure & Controllers
```
backend/src/main/java/com/varellion/store/
├── admin/
│   ├── catalog/
│   │   ├── controller/
│   │   │   ├── AdminCategoryController.java   # 6 endpoints (CRUD + status)
│   │   │   └── AdminProductController.java    # 6 endpoints (CRUD + status)
│   │   ├── dto/                               # 8 DTOs (Create/Update/Toggle/Paged)
│   │   └── service/                           # AdminProductService & AdminCategoryService
│   ├── customer/
│   │   ├── controller/AdminCustomerController.java # 4 endpoints (list, detail, orders, status)
│   │   ├── dto/                               # 4 DTOs
│   │   └── service/AdminCustomerService.java  # Customer metrics & spend aggregation
│   ├── dashboard/
│   │   ├── controller/AdminDashboardController.java # 3 endpoints (summary, status-stats, sales)
│   │   ├── dto/                               # DashboardSummaryDto, SalesAnalyticsDto
│   │   └── service/AdminDashboardService.java # Revenue & KPI calculations
│   └── order/
│       ├── controller/AdminOrderController.java # 6 endpoints (list, stats, detail, status, notes, address)
│       └── dto/                               # 5 DTOs
├── catalog/                                   # Storefront catalog entities & services
├── customer/                                  # Customer profile entity & services
├── order/                                     # Order processing, state machine & inventory
├── security/                                  # Spring Security, JWT, Google OAuth
└── common/                                    # ApiResponse<T>, GlobalExceptionHandler
```

### 3.2 Security & Authorization
- **Security Configuration:** [`backend/src/main/java/com/varellion/store/security/config/SecurityConfig.java`](file:///home/mohamed-saad/Desktop/BRAND/backend/src/main/java/com/varellion/store/security/config/SecurityConfig.java).
- **Rule:** `/api/admin/**` requires `hasRole('ADMIN')`.
- **Method Security:** `@EnableMethodSecurity` active. All admin controllers have class-level `@PreAuthorize("hasRole('ADMIN')")`.
- **JWT:** Stateless HMAC-SHA signed JWT (15-min access token) with HttpOnly refresh cookie (7-day validity).

---

## 4. Database Schema & Entity Inventory

### 4.1 Flyway Migration History
Located in [`backend/src/main/resources/db/migration/`](file:///home/mohamed-saad/Desktop/BRAND/backend/src/main/resources/db/migration):
- `V1__create_customers_and_addresses.sql`: Customer profiles and addresses.
- `V2__create_categories.sql`: Category tree and metadata.
- `V3__create_product_inventory_and_movements.sql`: Products, stock quantity, reserved quantity, and SKU.
- `V4__create_carts_and_cart_items.sql`: Cart module.
- `V5__create_orders_module.sql`: Orders, OrderItems, Order status check constraint.
- `V6__create_users_table.sql`: Public users table with `email`, `username`, `password`, `role`.
- `V7__secure_users_table.sql`: Security flags and lockout tracking.
- `V8__decouple_customers_from_auth_users.sql`: Separates customer profile from internal user table.
- `V9__seed_catalog_products.sql`: Seed data for products.
- `V10__cleanup_legacy_auth_and_indexes.sql`: Foreign keys and indexes.
- `V11__add_order_status_history_trigger.sql` & `V13__fix_order_status_history_and_drop_trigger.sql`: Order audit trail.

### 4.2 Verified Database Tables & Counts
From live Supabase connection:
- `public.users`: 29 rows. 4 rows with `role = 'ADMIN'`.
- `public.customers`: 21 rows.
- `public.products`: 9 commercial products with stock and SKUs.
- `public.categories`: 3 active categories.
- `public.orders`: 14 historical orders.
- `public.order_items`: 18 order items.
- `public.order_status_history`: Audit trail for state transitions.

---

## 5. Infrastructure & Deployment Inventory

- **Docker:** [`backend/Dockerfile`](file:///home/mohamed-saad/Desktop/BRAND/backend/Dockerfile) (Multi-stage Eclipse Temurin Java 21 build).
- **Docker Compose:** [`backend/compose.prod.yml`](file:///home/mohamed-saad/Desktop/BRAND/backend/compose.prod.yml) and root [`compose.prod.yml`](file:///home/mohamed-saad/Desktop/BRAND/compose.prod.yml).
- **Reverse Proxy:** [`backend/nginx.conf`](file:///home/mohamed-saad/Desktop/BRAND/backend/nginx.conf) configured for SSL termination and upstream routing.
- **Database Connection:** Supabase Transaction Pooler (`aws-0-eu-west-1.pooler.supabase.com:6543/postgres?sslmode=require&prepareThreshold=0`).
