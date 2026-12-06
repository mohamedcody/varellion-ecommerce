# VARELLION — P1 Remediation Investigation & Implementation Plan

> **Document Status:** PLANNING & AUDIT ONLY (No production code or database changes executed)  
> **Target File:** `docs/audits/P1_REMEDIATION_IMPLEMENTATION_PLAN.md`  
> **Scope:** Deep technical validation and phased remediation roadmap for all 8 P1 findings (`INV-01`, `INV-02`, `ORD-02`, `CAT-01`, `SEC-03`, `SEC-04`, `BRAND-01`, `SEC-05`) from `VARELLION_AUDIT_REPORT.md`  
> **Prepared:** 2026-12-02  

---

## 1. Executive Summary

All 5 P0 blockers (`SEC-01/DB-01`, `CRO-01`, `SEC-02`, `ORD-01`, `FSM-01`) have been remediated in the current working tree, leaving the 8 P1 high-severity reliability, inventory-accounting, security, and legal-compliance issues as the primary barriers to production launch.

Direct inspection of the repository confirms **7 of the 8 P1 issues as `CONFIRMED`** and **1 (`SEC-05`) as `PARTIALLY CONFIRMED`** (anonymous `anon` access to `public.customers` and `public.customer_addresses` was already revoked in `V1`, whereas `authenticated` PostgREST grants remain active alongside unrevoked `SELECT` on `orders`/`order_items`).

During investigation, several critical architectural facts and hidden risks were uncovered that directly shape this plan:
1. **No `inventory_movements` table exists yet:** Despite its filename, `V3__create_product_inventory_and_movements.sql` only adds columns to `public.products`. Full inventory auditability requires creating `public.inventory_movements` plus `public.return_receipts` / `public.return_receipt_items`.
2. **Pre-existing test failure in working tree:** Running `mvn test -B` today reports `292 tests run, 1 failure` (`ProductControllerTest.shouldReturnProducts` fails with HTTP `500` because `ProductController.java:35` now invokes the 6-argument `ProductService.getProducts(..., inStock, page, limit)` overload while `ProductControllerTest.java:81` still stubs the 5-argument overload).
3. **`PaymentMethod` naming drift:** The frontend and test suites strictly use `'CARD'` (and `'CASH_ON_DELIVERY'`, `'INSTAPAY'`, `'VODAFONE_CASH'`), whereas `VARELLION_AUDIT_REPORT.md` proposed `'ONLINE_CARD'`. Adopting `'ONLINE_CARD'` without mapping would break checkout; the database must use `'CARD'` (and `'UNKNOWN'` for unverified historical records).
4. **Optimistic locking trap on `Product`:** Simply adding `@Version` to `Product.java` will **not** stop an admin from overwriting concurrent checkout stock deductions unless `AdminProductDto` exposes `version`, `UpdateProductRequest` carries `version`, and `AdminProductService.updateProduct` validates it (or separates stock adjustments from metadata edits).
5. **Java version mismatch:** `backend/pom.xml:21` specifies `<java.version>17</java.version>`, while `.github/workflows/backend-ci.yml:39` and `backend/Dockerfile:2,10` build and run on Temurin Java 21 (locally `Java 21.0.13.1` is active).
6. **`BRAND-01` extends into database seed data:** Unsupported Sapphire Crystal claims appear not only in `ProductDetailClient.tsx`, but also in `V9__seed_catalog_products.sql` (`watches` category description and two watch product descriptions) and `frontend/src/data/mockProducts.ts`.

---

## 2. Actual Repository State

### 2.1 Git & Working Tree State
- **Active branch:** `main` (HEAD at `0198e7f` — `"feat: complete backend deployment and server configurations"`).
- **Working tree status:** Heavily modified with uncommitted P0 fixes, admin portal updates, and SEO/UI changes across ~70 tracked modified files plus untracked directories/files (`.github/`, `VARELLION_AUDIT_REPORT.md`, `docs/`, `V14__secure_postgrest_product_exposure.sql`, `ConvertToCodRequest.java`, `OrderSecurityIntegrationTest.java`, `OrderStatusTest.java`, frontend test suites, and admin components).
- **Rule compliance:** All uncommitted work was preserved untouched; no branch switch or file mutation was performed.

### 2.2 Stack & Runtime Configuration Verified in Repo
| Component | Verified Value | Source |
|---|---|---|
| Spring Boot | `3.3.4` (Parent POM) | `backend/pom.xml:9-10` |
| Maven `<java.version>` | `17` | `backend/pom.xml:21` |
| CI / Docker / Local JDK | OpenJDK `21` (`21.0.13.1` local) | `.github/workflows/backend-ci.yml:39`, `backend/Dockerfile:2,10` |
| Database / Pooler | PostgreSQL 17 on Supabase (`aws-0-eu-west-1.pooler.supabase.com:6543`) | `backend/check_db.sh:23-24`, `backend/docs/database/DATABASE_SCHEMA.md:4` |
| HikariCP Pool | `maximum-pool-size=10`, `minimum-idle=2`, `open-in-view=false`, `ddl-auto=validate` | `backend/src/main/resources/application.properties:22-35` |
| Flyway Config | Dev `validate-on-migrate=false`; Prod `validate-on-migrate=true`; `baseline-version=0` | `application.properties:43-47`, `application-prod.properties:17-20` |
| Production Topology | Single `varellion-backend-prod` container (`172.28.0.20`) behind `nginx` (`172.28.0.10`) | `backend/deploy/compose.prod.yml:1-69`, `backend/deploy/nginx.conf:40-75` |
| Store Properties | `varellion.store.reservation-hours=${ORDER_RESERVATION_HOURS:24}`, `low-stock-threshold=5` | `application.properties:73-75`, `compose.prod.yml:25-27` |
| Caffeine Cache | **Not present** in `pom.xml` | `backend/pom.xml:29-139` |
| Scheduling | `@EnableScheduling` active on `VarellionApplication` (only `RateLimitFilter.cleanupExpiredEntries` uses `@Scheduled`) | `VarellionApplication.java:12`, `RateLimitFilter.java:128` |
| Frontend | Next.js `^15.2.1`, React `^19.0.0`, TypeScript `^5.8.2` (strict), Vitest `^5.0.5` | `frontend/package.json:17-35` |

### 2.3 Existing Flyway Migrations Inventory (`V1`–`V14`)
| Migration | Actual Effect |
|---|---|
| `V1__create_customers_and_addresses.sql` | Creates `customers` and `customer_addresses` with RLS; revokes all from `PUBLIC, anon, authenticated`, then grants `SELECT`/`UPDATE(full_name, phone_number)` on `customers` and `SELECT, INSERT, UPDATE, DELETE` on `customer_addresses` to `authenticated`. |
| `V2__create_categories.sql` | Creates `set_updated_at()`, `categories`, `products`, `product_images`; enables RLS; grants `SELECT` on all 3 tables to `anon, authenticated`. |
| `V3__create_product_inventory_and_movements.sql` | Adds `sku`, `cost_price`, `stock_quantity`, `reserved_quantity`, `chk_stock_available (reserved_quantity <= stock_quantity)`, `idx_products_sku` to `public.products`. Does **not** create `inventory_movements`. |
| `V4__create_carts_and_cart_items.sql` | Creates `carts`, `cart_items`, RLS policies, revokes `anon`. |
| `V5__create_orders_module.sql` | Creates `orders` (with 10-state `order_status` CHECK constraint including `RETURNED` and `EXCHANGED`, plus partial index `idx_orders_confirmation_deadline`), `order_items`, `order_status_history`; revokes `INSERT, UPDATE, DELETE` on `orders`/`order_items` and `ALL` on `order_status_history` from `anon, authenticated`. |
| `V6__create_users_table.sql` | Creates `public.users` (`id BIGSERIAL`, `email`, `username`, `password`, `role`, `enabled`, `email_verified`, `failed_attempts`, `lockout_time`). |
| `V7__secure_users_table.sql` | Enables `FORCE ROW LEVEL SECURITY` on `public.users`; revokes `ALL` on `users` and `users_id_seq` from `anon, authenticated`. |
| `V8__decouple_customers_from_auth_users.sql` | Drops `customers_user_id_fkey` (`auth.users`) and trigger `on_auth_user_created_customer`; adds `customers.user_account_id BIGINT REFERENCES public.users(id)`. |
| `V9__seed_catalog_products.sql` | Seeds 3 categories, 6 products (`VAR-W-EMR-01`, `VAR-W-OBS-02`, `VAR-W-SKL-03`, `VAR-L-COB-01`, `VAR-L-CRD-02`, `VAR-A-CUF-01`), and images. |
| `V10__cleanup_legacy_auth_and_indexes.sql` | Drops legacy `order_status_history_actor_id_fkey`, drops duplicate indexes, adds `idx_products_category_active`, revokes `ALL` on `carts`/`cart_items` from `anon, authenticated`. |
| `V11__add_order_status_history_trigger.sql` | Added `trg_orders_status_history` (subsequently dropped in `V13`). |
| `V12__add_version_to_orders.sql` | Adds `version BIGINT NOT NULL DEFAULT 0` to `public.orders`. |
| `V13__fix_order_status_history_and_drop_trigger.sql` | Drops `trg_orders_status_history`; converts `order_status_history.actor_id` to `BIGINT` FK -> `public.users(id)`. |
| `V14__secure_postgrest_product_exposure.sql` | Revokes table-level privileges on `public.products` from `PUBLIC, anon, authenticated`; grants column-level `SELECT` (excluding `cost_price`, `stock_quantity`, `reserved_quantity`) to `anon, authenticated`; grants `ALL` to `service_role`. |

### 2.4 Baseline Verification Results (Read-Only Non-Destructive Runs)
- **Backend (`cd backend && mvn test -B`):** `Tests run: 292, Failures: 1, Errors: 0, Skipped: 0` (against H2 PostgreSQL-mode test DB with `spring.flyway.enabled=false`).
  - Only failure: `ProductControllerTest.shouldReturnProducts:91` (`Status expected:<200> but was:<500>`).
- **Frontend (`cd frontend && npm test`):** `Test Files 36 passed (36), Tests 236 passed (236)` (20.34s).
- **Frontend type-check (`cd frontend && npm run type-check`):** Passed with exit code `0`.

---

## 3. Skills and References Inspected

### 3.1 Repository Skill & Agent Roots Discovered
- `backend/.agents/skills` (symlink -> `backend/awesome-agent-skills-main/skills/`), `backend/.agents/teamwork/`
- `backend/awesome-agent-skills-main/AGENTS.md` and `skills/` catalog
- `backend/agent-skills/skills/` (`api-backend`, `security`, `qa-testing`, `data`, etc.)
- `frontend/.agents/skills/` and `frontend/skills/` (`accessibility-compliance-audit`, `design-to-code`, `frontend-ui-engineering`, `ui-verification`, `web-motion-and-animation`)
- Note: No root `AGENTS.md`, `CLAUDE.md`, or `.claude/` directory exists at the repository root.

### 3.2 Relevant Skills & References Read and Applied
| Skill / Reference | Location | Key Instructions Applied to This Plan |
|---|---|---|
| `admin-order-management` | `backend/awesome-agent-skills-main/skills/admin-order-management/SKILL.md` | Keep admin order mutations under `/api/admin/orders`, enforce server `ROLE_ADMIN`, delegate transitions to `OrderStatus` + `OrderService`, record actor/reason/timestamp in history, return `ApiResponse`/`ErrorResponse`. |
| `database-schema-designer` | `backend/awesome-agent-skills-main/skills/database-schema-designer/SKILL.md` | Lock-aware DDL, non-destructive forward-only migrations, backfill integrity before constraints, explicit indexes for hot operational predicates. |
| `security-and-hardening` | `backend/awesome-agent-skills-main/skills/security-and-hardening/SKILL.md` | STRIDE threat modeling, strict trust boundaries, server-side authorization & validation, explicit note that multi-instance rate limiting requires shared backing store while single-instance can use bounded in-memory cache. |
| `writing-plans` | `backend/awesome-agent-skills-main/skills/writing-plans/SKILL.md` | Bite-sized tasks with exact file paths, signatures, failing-test-first steps, verification commands, and explicit review focus. |
| `03-SKILLS-UTILIZATION.md` | `backend/docs/admin/03-SKILLS-UTILIZATION.md` | Documents repository conventions (`ApiResponse`, `Idempotency-Key` on financial/inventory mutations, `PESSIMISTIC_WRITE` + sorted UUIDs). |
| `04-DATABASE-AND-BUSINESS-RULES.md` | `docs/admin-audit/04-DATABASE-AND-BUSINESS-RULES.md` | Defines the 10-state FSM, Two-Tier Inventory Model (`ATS = stock_quantity - reserved_quantity`), and `SEC-INV-01` deadlock prevention policy. |
| `07-DATABASE-IMPACT-ANALYSIS.md` | `backend/docs/admin/07-DATABASE-IMPACT-ANALYSIS.md` | Prior planning blueprint for `inventory_movements` ledger and `products.version` (originally numbered `V14` before `V14__secure_postgrest_product_exposure.sql` took that slot, pushing new migrations to `V15+`). |
| `2026-12-02-fsm-01-14day-returns-exchanges.md` | `docs/superpowers/plans/2026-12-02-fsm-01-14day-returns-exchanges.md` | Confirms `FSM-01` deliberately deferred post-delivery stock restoration to `INV-01` physical inspection. |
| `HOSTINGER_DEPLOYMENT_GUIDE.md` & `compose.prod.yml` & `nginx.conf` | `backend/deploy/` | Confirms single-container backend behind Nginx (`172.28.0.10`) connecting to Supabase Pooler (`:6543`). |

---

## 4. Validation Status of All 8 P1 Issues

| ID | Issue Title | Status | Summary of Reality |
|---|---|---|---|
| **INV-01** | Missing Restocking Workflow for Returned Orders | **CONFIRMED** | Post-shipment transitions (`RETURNED`, `CANCELLED` after `SHIPPED`, `DELIVERY_FAILED`) intentionally skip stock updates; no `restockOrderItems`, return-receipt entity, or `inventory_movements` table exists. |
| **INV-02** | Missing Scheduled Expired Reservation Cleanup | **CONFIRMED** | `@EnableScheduling` exists on `VarellionApplication`, and `OrderReservationService` calculates 24h deadlines, but **no** `cancelExpiredReservations()` method or `@Scheduled` cleanup job exists. |
| **ORD-02** | Missing `payment_method` Database Column | **CONFIRMED** | `orders` table and `Order.java` lack `payment_method`. `OrderService` writes payment text into `adminNotes` and `mapToDto()` never maps it, causing `OrderResponseDto` to default to `"CASH_ON_DELIVERY"` on all reads. |
| **CAT-01** | Missing Optimistic Locking on `Product` | **CONFIRMED** | `products` table and `Product.java` lack `version`/`@Version`. `AdminProductService.updateProduct` unconditionally overwrites `stockQuantity`, and `UpdateProductRequest` carries no version check. |
| **SEC-03** | Rate Limiter Fail-Open at 50,000 IP Entries | **CONFIRMED** | `RateLimitFilter` uses `ConcurrentHashMap` with `MAX_TRACKED_IPS = 50_000`; when full, `requestCounts.compute` returns `null` and `doFilterInternal` explicitly fails open. |
| **SEC-04** | Order Creation Endpoints Missing Rate Limiting | **CONFIRMED** | `RateLimitFilter` only matches `/api/auth`, `/api/orders/lookup`, `/api/orders/track`, `/api/upload`, `/api/ai`. `POST /api/orders`, `POST /api/orders/guest`, and `POST /api/orders/convert-to-cod` are unthrottled. |
| **BRAND-01** | False Product Manufacturing and Material Claims | **CONFIRMED** | `ProductDetailClient.tsx` hardcodes `Sapphire Crystal`, `Cairo Origin`, and `صناعة يدوية فاخرة في ورش القاهرة`. Additionally, `V9__seed_catalog_products.sql` and `mockProducts.ts` embed Sapphire claims in descriptions, and `Product` lacks structured specification fields. |
| **SEC-05** | Excessive `authenticated` Role Permissions in PostgREST | **PARTIALLY CONFIRMED** | `V1` already revoked `anon` on `customers` and `customer_addresses` (so the report's claim of `anon` leaks on `customers` is **incorrect**). However, `V1` granted `SELECT`/`UPDATE` on `customers` and `ALL` on `customer_addresses` to `authenticated`, and `V5` left `SELECT` unrevoked for `authenticated` (and without explicit `REVOKE SELECT` from `anon`) on `orders`/`order_items`. |

---

## 5. Evidence with Exact File Paths and Line Numbers

### `INV-01`
- `backend/src/main/java/com/varellion/store/order/service/OrderService.java:502-553` — `updateOrderStatus` restricts stock/reservation mutations to `isPreShipmentState` (`PENDING_CUSTOMER_CONFIRMATION`, `CONFIRMED`, `PREPARING`). Lines `506-508` explicitly comment that post-shipment transitions must not auto-increment `stockQuantity`.
- `backend/src/main/java/com/varellion/store/order/entity/OrderStatus.java:42-52` — Permits `SHIPPED -> RETURNED | CANCELLED | DELIVERY_FAILED`, `DELIVERY_FAILED -> RETURNED | CANCELLED`, `DELIVERED -> RETURNED | EXCHANGED`.
- `backend/src/main/resources/db/migration/V3__create_product_inventory_and_movements.sql:10-28` — Only alters `public.products`; no `inventory_movements` table exists.

### `INV-02`
- `backend/src/main/java/com/varellion/store/VarellionApplication.java:12` — `@EnableScheduling` is enabled.
- `backend/src/main/java/com/varellion/store/order/service/OrderReservationService.java:20-41` — Contains only `calculateConfirmationDeadline()` (hardcoding `.plusHours(24)` instead of reading `varellion.store.reservation-hours`) and `isReservationExpired(Order)`. Zero `@Scheduled` methods exist.
- `backend/src/main/java/com/varellion/store/order/service/OrderService.java:250` — Sets `.confirmationDeadline(OffsetDateTime.now().plusHours(24))`.
- `backend/src/main/resources/db/migration/V5__create_orders_module.sql:84-85` — Partial index `idx_orders_confirmation_deadline` already exists on `(confirmation_deadline) WHERE order_status = 'PENDING_CUSTOMER_CONFIRMATION'`.
- `backend/src/main/resources/application.properties:74` — Defines `varellion.store.reservation-hours=${ORDER_RESERVATION_HOURS:24}` (currently unused in Java).

### `ORD-02`
- `backend/src/main/resources/db/migration/V5__create_orders_module.sql:12-78` — `public.orders` has no `payment_method` column.
- `backend/src/main/java/com/varellion/store/order/entity/Order.java:26-107` — No `paymentMethod` field.
- `backend/src/main/java/com/varellion/store/order/dto/OrderResponseDto.java:42-43` — `@Builder.Default private String paymentMethod = "CASH_ON_DELIVERY";`.
- `backend/src/main/java/com/varellion/store/order/dto/CreateOrderRequest.java:42-43` — `@Builder.Default private String paymentMethod = "CASH_ON_DELIVERY";` (unvalidated string).
- `backend/src/main/java/com/varellion/store/order/service/OrderService.java:229-232, 282-284, 433-459, 672-686` — Writes payment info to `adminNotes`, sets `dto.setPaymentMethod` only on `createOrder` return, omits it completely in `mapToDto()`, and detects COD via `adminNotes.contains("CASH_ON_DELIVERY")` in `convertToCashOnDelivery()`.
- `frontend/src/types/index.ts:184-188`, `frontend/src/app/checkout/page.tsx:108`, `frontend/src/app/checkout/success/page.tsx:211,418`, `frontend/src/components/orders/OrderTrackingCard.tsx:86,264` — Frontend strictly uses `'CASH_ON_DELIVERY'`, `'CARD'`, `'INSTAPAY'`, `'VODAFONE_CASH'`.

### `CAT-01`
- `backend/src/main/java/com/varellion/store/catalog/entity/Product.java:25-78` — No `@Version` field.
- `backend/src/main/java/com/varellion/store/admin/catalog/service/AdminProductService.java:171-235` — `updateProduct` loads `Product` inside the HTTP `PUT` transaction and executes `product.setStockQuantity(request.getStockQuantity());` (`line 210`) without any version comparison.
- `backend/src/main/java/com/varellion/store/admin/catalog/dto/UpdateProductRequest.java:22-61` & `AdminProductDto.java:21-41` — Neither DTO includes `version`.
- `backend/src/main/java/com/varellion/store/common/exception/GlobalExceptionHandler.java:194-205` — Already catches `ObjectOptimisticLockingFailureException` and `OptimisticLockException` and returns `409 Conflict`, but hardcodes the order-specific message `"تم تعديل الطلب بواسطة جلسة أخرى..."`.

### `SEC-03`
- `backend/src/main/java/com/varellion/store/security/filter/RateLimitFilter.java:29-31, 77-92, 128-138` — `ConcurrentHashMap<String, RateLimitEntry>` capped at `MAX_TRACKED_IPS = 50_000`; returns `null` when full and fails open (`filterChain.doFilter(request, response)` at line `90`).
- `backend/pom.xml:29-139` — No `caffeine` dependency declared.

### `SEC-04`
- `backend/src/main/java/com/varellion/store/security/filter/RateLimitFilter.java:55-70` — Matches only `/api/auth`, `/api/orders/lookup`, `/api/orders/track`, `/api/upload`, `/api/ai`.
- `backend/src/main/java/com/varellion/store/order/controller/OrderController.java:34-80` — `POST /api/orders`, `POST /api/orders/guest`, `POST /api/orders/convert-to-cod` receive no rate-limit enforcement.
- `backend/src/main/java/com/varellion/store/security/config/SecurityConfig.java:66, 85-87` — `/api/orders/guest` and `/api/orders/convert-to-cod` are `permitAll()`; `RateLimitFilter` runs before `LogoutFilter` and `JwtAuthenticationFilter`.

### `BRAND-01`
- `frontend/src/app/products/[slug]/ProductDetailClient.tsx:321-387` — Hardcodes `Sapphire Crystal` (`line 349`), `تصميم وتجميع فاخر معتمد في القاهرة (Cairo Origin)` (`line 357`), `صناعة يدوية فاخرة في ورش القاهرة (Cairo Origin)` (`line 380`), plus unverified hardcoded material/water-resistance/RFID rows (`lines 341-376`).
- `backend/src/main/resources/db/migration/V9__seed_catalog_products.sql:12-13, 27-28, 39-40` — Seeded category/product descriptions also assert Sapphire Crystal.
- `frontend/src/data/mockProducts.ts:45, 111` — Mirrors `V9` descriptions.
- `frontend/src/__tests__/seo/milestone2-challenge.test.tsx:326-381` — Asserts hardcoded spec table labels/values on `ProductDetailClient`.

### `SEC-05`
- `backend/src/main/resources/db/migration/V1__create_customers_and_addresses.sql:185-204` — Revokes all from `PUBLIC, anon, authenticated` (`lines 185-189`), then grants `SELECT` and `UPDATE(full_name, phone_number)` on `customers` and `SELECT, INSERT, UPDATE, DELETE` on `customer_addresses` to `authenticated` (`lines 194-203`), guarded by RLS `auth.uid()` (`lines 120-179`).
- `backend/src/main/resources/db/migration/V5__create_orders_module.sql:194-196` — Revokes `INSERT, UPDATE, DELETE` on `orders` and `order_items` from `anon, authenticated`, leaving `SELECT` unrevoked on `orders`/`order_items`.
- `backend/src/main/resources/db/migration/V8__decouple_customers_from_auth_users.sql:7-29` — Decoupled `customers` from `auth.users` and bound it to `public.users(id)`.
- `backend/src/main/resources/db/migration/V14__secure_postgrest_product_exposure.sql:11-56` — Only restricts `public.products`.

---

## 6. Root Cause Analysis

| Issue | Root Cause |
|---|---|
| **INV-01** | `FSM-01` opened `DELIVERED -> RETURNED | EXCHANGED` and `OrderService` disabled auto-restocking on post-shipment transitions to avoid unverified stock increases, but the compensating warehouse receipt entity, inventory ledger, and `restockOrderItems` API were never built. |
| **INV-02** | `V5` created `confirmation_deadline` and `idx_orders_confirmation_deadline`, and `VarellionApplication` enabled `@EnableScheduling`, but the actual `@Scheduled` worker calling `cancelExpiredReservations()` was omitted from `OrderReservationService`. |
| **ORD-02** | `V5` omitted a `payment_method` column; checkout stored the method string in `adminNotes` as a temporary workaround, and `OrderResponseDto` defaulted `paymentMethod` to `"CASH_ON_DELIVERY"` while `mapToDto()` never populated it. |
| **CAT-01** | Unlike `orders` (which received `version` in `V12`), `products` never received a `version` column or `@Version` field, and `AdminProductService.updateProduct` performs full-entity replacement including `stockQuantity` without passing or checking client version. |
| **SEC-03** | `RateLimitFilter` guarded memory with a raw `ConcurrentHashMap` size check that returns `null` and fails open instead of using an LRU/TinyLFU bounded cache with eviction and safe fallback behavior. |
| **SEC-04** | `RateLimitFilter` path matching was written for auth, lookup, and upload routes only, omitting order creation and payment fallback endpoints (`POST /api/orders`, `POST /api/orders/guest`, `POST /api/orders/convert-to-cod`). |
| **BRAND-01** | `Product` schema lacked structured specification attributes, so `ProductDetailClient.tsx` substituted generic hardcoded luxury copy (claiming Cairo workshops and Sapphire Crystal) across all products, reinforced by optimistic seed descriptions in `V9`. |
| **SEC-05** | Initial Supabase-first migrations (`V1`, `V5`) granted `authenticated` PostgREST access assuming `auth.uid()` ownership. After `V8` migrated authentication to Spring Boot (`public.users`), PostgREST `authenticated` grants on `customers`, `customer_addresses`, `orders`, and `order_items` were left behind as dead/excessive surface area. |

---

## 7. Proposed Technical Solutions

### 7.1 `INV-01` — Auditable Warehouse Return-Receipt & Restocking Workflow

#### Inventory Accounting Model (Single Authoritative Model Across `INV-01`, `INV-02`, `CAT-01`)
```text
Order Created (pre-shipment):
  stock_quantity     unchanged
  reserved_quantity  += qty        (ATS = stock_quantity - reserved_quantity decreases)

Pre-Shipment Cancel / Expire (PENDING_CUSTOMER_CONFIRMATION | CONFIRMED | PREPARING -> CANCELLED | EXPIRED):
  stock_quantity     unchanged
  reserved_quantity  -= qty        (ATS increases)

Shipment Dispatch (CONFIRMED | PREPARING -> SHIPPED, or direct -> DELIVERED):
  stock_quantity     -= qty        (physical stock leaves warehouse)
  reserved_quantity  -= qty        (reservation settled; ATS unchanged)

Post-Shipment Status Change (SHIPPED | DELIVERY_FAILED -> DELIVERY_FAILED | RETURNED | CANCELLED, or DELIVERED -> RETURNED | EXCHANGED):
  stock_quantity     unchanged     (status alone NEVER restores sellable stock)
  reserved_quantity  unchanged

Physical Warehouse Return Receipt (POST /api/admin/orders/{orderNumber}/return-receipt):
  For each accepted sellable unit:
    stock_quantity   += acceptedSellableQty   (ATS increases)
  For each damaged/rejected unit:
    stock_quantity   unchanged                (logged as RETURN_DAMAGED / RETURN_REJECTED; never enters ATS)
```

#### Data Model & Workflow Design
1. **New Column on `public.orders`:** Add `shipped_at TIMESTAMPTZ NULL`, populated once when an order transitions into `SHIPPED` (or `DELIVERED` if `shipped_at` is null). This provides an authoritative, O(1) check distinguishing **post-shipment `CANCELLED`** (eligible for return receipt) from **pre-shipment `CANCELLED`** (already released reservation; **must reject** return receipt to prevent phantom stock inflation!).
2. **New Tables (Append-Only Ledger + Return Receipts):**
   - `public.return_receipts`: `receipt_id UUID PK`, `order_id UUID NOT NULL FK -> orders(order_id)`, `idempotency_key VARCHAR(128) UNIQUE`, `received_by BIGINT NOT NULL FK -> users(id)`, `warehouse_notes TEXT`, `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`.
   - `public.return_receipt_items`: `receipt_item_id UUID PK`, `receipt_id UUID NOT NULL FK -> return_receipts(receipt_id)`, `order_item_id UUID NOT NULL FK -> order_items(order_item_id)`, `product_id UUID NULL FK -> products(product_id)`, `accepted_sellable_qty INTEGER NOT NULL CHECK (accepted_sellable_qty >= 0)`, `damaged_qty INTEGER NOT NULL CHECK (damaged_qty >= 0)`, `condition_notes TEXT`, `CHECK (accepted_sellable_qty + damaged_qty > 0)`.
   - `public.inventory_movements`: `movement_id UUID PK`, `product_id UUID NOT NULL FK -> products(product_id)`, `order_id UUID NULL FK -> orders(order_id)`, `receipt_id UUID NULL FK -> return_receipts(receipt_id)`, `movement_type VARCHAR(40) NOT NULL CHECK (movement_type IN ('RESERVATION_CREATED','RESERVATION_RELEASED','RESERVATION_EXPIRED','SHIPMENT_DEDUCTED','RETURN_RESTOCKED','RETURN_DAMAGED','ADMIN_ADJUSTMENT'))`, `quantity_delta INTEGER NOT NULL`, `reserved_delta INTEGER NOT NULL DEFAULT 0`, `stock_after INTEGER NOT NULL`, `reserved_after INTEGER NOT NULL`, `actor_id BIGINT NULL FK -> users(id)`, `reason TEXT`, `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`.
3. **API Contract & Business Rules (`POST /api/admin/orders/{orderNumber}/return-receipt`):**
   - Protected by `@PreAuthorize("hasRole('ADMIN')")` (and future granular `inventory:update`).
   - Requires `Idempotency-Key` header (backed by DB `UNIQUE(idempotency_key)` in `return_receipts`, NOT volatile in-memory cache). If key already exists for the same `orderNumber`, returns the existing receipt `200 OK` (idempotent replay); if key was used on a different order, returns `409 Conflict`.
   - Acquires pessimistic write lock on `Order` (`findByOrderNumberWithDetailsForUpdate`).
   - **Eligibility Check:** Order must be in `RETURNED` or `EXCHANGED` status, **OR** in `CANCELLED` status with `order.getShippedAt() != null` (or historical `SHIPPED` record in `orderStatusHistory` for legacy orders prior to migration). Orders in `PENDING_CUSTOMER_CONFIRMATION`, `CONFIRMED`, `PREPARING`, `EXPIRED`, `SHIPPED`, `DELIVERY_FAILED`, or `DELIVERED` are rejected with `400 BusinessException` (e.g., `DELIVERY_FAILED` must transition to `RETURNED` or `CANCELLED` upon courier handover to warehouse before restocking).
   - **Partial & Multi-Product Return Support:** Request payload accepts a list of `{ orderItemId, acceptedSellableQty, damagedQty, conditionNotes }`. Duplicate `orderItemId`s in the same request are rejected.
   - **Double-Restocking Guard:** Under the `Order` pessimistic lock, query `SUM(accepted_sellable_qty + damaged_qty)` already recorded across prior `return_receipt_items` for each `orderItemId`. Reject if `priorProcessed + acceptedSellableQty + damagedQty > orderItem.getQuantity()`.
   - **Deadlock-Free Product Locking:** Sort distinct `productId`s in ascending `UUID` order (`TreeMap`) and call `productRepository.findByIdForUpdate(productId)` before incrementing `stockQuantity += acceptedSellableQty` (Hibernate automatically increments `Product.version` too, protecting against concurrent admin edits!).
   - **Auditability:** Insert `ReturnReceipt`, `ReturnReceiptItem`s, `InventoryMovement` rows (for both sellable restock and damaged write-off), and an `OrderStatusHistory` note entry documenting the warehouse receipt without illegally mutating terminal `OrderStatus`.

### 7.2 `INV-02` — Reliable Scheduled Expired Reservation Cleanup
1. **Configuration Binding:** Inject `@Value("${varellion.store.reservation-hours:24}") int reservationHours` into `OrderReservationService` and `OrderService` so `application.properties` (`ORDER_RESERVATION_HOURS`) is actually honored everywhere.
2. **Scheduled Job:** Add `ReservationCleanupScheduler` (or method in `OrderReservationService`) annotated with:
   ```java
   @Scheduled(cron = "${varellion.store.reservation-cleanup-cron:0 */15 * * * *}")
   ```
   Wait: make sure `Test` contexts don't unexpectedly race during unit tests (`@ConditionalOnProperty(name = "varellion.store.reservation-cleanup-enabled", havingValue = "true", matchIfMissing = true)` and disable in `application-test.properties` if needed while testing `cancelExpiredReservations()` directly!).
3. **PostgreSQL Locking & Batch Execution (`SKIP LOCKED` + Per-Order Isolation):**
   - Process in bounded chunks (e.g., `batchSize = 25`, `maxBatchesPerRun = 20` -> max 500 orders per tick to bound runtime and HikariCP hold time on Supabase Pooler `:6543`).
   - **PostgreSQL `FOR UPDATE SKIP LOCKED` strategy:**
     - Using a native query in `OrderRepository` (or `EntityManager` when dialect is PostgreSQL, with H2-safe fallback or PostgreSQL-native query verified on Testcontainers/Postgres):
       ```sql
       SELECT o.order_id
       FROM public.orders o
       WHERE o.order_status = 'PENDING_CUSTOMER_CONFIRMATION'
         AND (
               (o.confirmation_deadline IS NOT NULL AND o.confirmation_deadline <= :cutoffNow)
            OR (o.confirmation_deadline IS NULL AND o.created_at <= :legacyCutoff)
         )
       ORDER BY COALESCE(o.confirmation_deadline, o.created_at) ASC
       LIMIT :batchSize
       FOR UPDATE OF o SKIP LOCKED
       ```
     - **Important Transaction Boundary Choice:**
       - If the outer loop opens one `TransactionTemplate` per batch of 25 (`FOR UPDATE SKIP LOCKED` holds row locks for all 25 orders during the transaction) AND handles individual failures? Wait: in PostgreSQL, a single exception inside a transaction marks the Postgres transaction aborted (subsequent queries fail unless savepoints are used).
       - **Safer pattern:** Run a single-order `TransactionTemplate` (`Propagation.REQUIRES_NEW` or `TransactionTemplate`) loop:
         - In each iteration (up to `maxOrdersPerRun = 250`): query **`LIMIT 1 FOR UPDATE OF o SKIP LOCKED`** inside a short transaction, lock its `Product` rows in ascending `UUID` order (`findByIdForUpdate`), decrement `reservedQuantity = Math.max(0, reserved - qty)`, set `orderStatus = EXPIRED`, append `OrderStatusHistory` (`actorId = null`, reason = `"انتهت مهلة تأكيد الطلب تلقائياً بعد 24 ساعة"`), insert `InventoryMovement` (`RESERVATION_EXPIRED`), and commit!
         - If that single order hits a transient error, catch, log `WARN` with `orderNumber`, and continue to the next order without rolling back already-expired orders.
         - Stop early if `LIMIT 1 FOR UPDATE SKIP LOCKED` returns empty or `maxOrdersPerRun` is reached.
       - **Why `LIMIT 1` loop vs outer ID fetch + `REQUIRES_NEW`?** If you fetch 25 IDs in an outer read-only tx and release locks before `REQUIRES_NEW`, a second worker could pick the same 25 IDs; whereas `LIMIT 1 FOR UPDATE SKIP LOCKED` inside each short tx guarantees **zero duplicate processing** across concurrent instances/threads, **zero cross-order rollback poisoning**, and millisecond lock durations compatible with Supabase's `:6543` transaction pooler! (Note: measure throughput — 250 single-row commits at ~2-5ms each takes <1.25s; if higher throughput is ever needed, batch size 10 with savepoint/fallback is trivial to tune via property.)
4. **H2 Test Compatibility Note:** `application-test.properties` uses H2 (`MODE=PostgreSQL`). H2 2.2.x supports `FOR UPDATE` (`SKIP LOCKED` support varies by H2 version — verify during implementation or provide a clean repository abstraction tested against both H2 and real PostgreSQL/Testcontainers).
5. **Observability:** Log summary at end of run (`expiredCount`, `releasedUnits`, `errorCount`, `durationMs`) and expose Micrometer counters/gauges if `MeterRegistry` is present.

### 7.3 `ORD-02` — Authoritative `payment_method` Column, Enum & Historical Migration
1. **Enum Definition (`PaymentMethod.java`):**
   - Values matching **existing frontend & checkout contracts** (`frontend/src/types/index.ts:184-188`):
     - `CASH_ON_DELIVERY`
     - `CARD`
     - `INSTAPAY`
     - `VODAFONE_CASH`
     - `UNKNOWN` (database/read-only legacy marker for historical orders whose payment method could not be verified — **rejected** on new `CreateOrderRequest` submissions!).
2. **Database Schema (`V15`/`V16` forward-only migration):**
   - `ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS payment_method VARCHAR(30);`
   - **Honest Historical Data Migration (Zero Fabrication):**
     - Backfill rows strictly from verifiable evidence in `admin_notes`:
       1. If `admin_notes` contains `'طريقة الدفع: CASH_ON_DELIVERY'` -> `'CASH_ON_DELIVERY'`.
       2. Else if `admin_notes` matches `'طريقة الدفع المطلوبة: (CASH_ON_DELIVERY|CARD|INSTAPAY|VODAFONE_CASH)'` -> extracted enum value.
       3. Else -> `'UNKNOWN'` (explicitly marking historical rows where payment method was overwritten or never persisted, rather than fabricating `'CASH_ON_DELIVERY'`).
     - Set `ALTER COLUMN payment_method SET NOT NULL`, `SET DEFAULT 'CASH_ON_DELIVERY'`, and add `CHECK (payment_method IN ('CASH_ON_DELIVERY', 'CARD', 'INSTAPAY', 'VODAFONE_CASH', 'UNKNOWN'))`.
3. **JPA & DTO Mapping:**
   - `Order.java`: `@Enumerated(EnumType.STRING) @Column(name = "payment_method", nullable = false, length = 30) private PaymentMethod paymentMethod = PaymentMethod.CASH_ON_DELIVERY;`
   - `CreateOrderRequest.java`: Validate `paymentMethod` using an allowlist (`CASH_ON_DELIVERY`, `CARD`, `INSTAPAY`, `VODAFONE_CASH`; reject `UNKNOWN` or invalid strings with `400 Bad Request`). Default to `CASH_ON_DELIVERY` if null/blank for backward compatibility.
   - `OrderService.createOrder()`: Persist `order.setPaymentMethod(...)` directly on `Order` instead of writing `"طريقة الدفع المطلوبة: ..."` into `adminNotes`.
   - `OrderService.mapToDto()`: Set `.paymentMethod(order.getPaymentMethod() != null ? order.getPaymentMethod().name() : PaymentMethod.UNKNOWN.name())`. Remove `@Builder.Default = "CASH_ON_DELIVERY"` from `OrderResponseDto` (or keep fallback strictly `UNKNOWN` if null) so misattribution can never silently recur.
   - `OrderService.convertToCashOnDelivery()`: Check `order.getPaymentMethod() == PaymentMethod.CASH_ON_DELIVERY` for idempotency (plus legacy `adminNotes` fallback), update `order.setPaymentMethod(PaymentMethod.CASH_ON_DELIVERY)`, and keep `OrderStatusHistory` audit log.
4. **Frontend Alignment (`OrderTrackingCard.tsx`, `checkout/success/page.tsx`, `admin/orders/page.tsx`, `types/index.ts`):**
   - Add `'UNKNOWN'` to `PaymentMethod` TypeScript type (for response display only, never selectable in `CheckoutForm`) and update `OrderTrackingCard.tsx:86` / `checkout/success/page.tsx:418` so `'UNKNOWN'` displays `"غير محدد — يرجى مراجعة خدمة العملاء"` instead of falsely displaying `"الدفع عند الاستلام"`.

### 7.4 `CAT-01` — Optimistic Locking & Safe Inventory Updates on `Product`
1. **Schema & Entity:**
   - Flyway migration: `ALTER TABLE public.products ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;` (matching `V12__add_version_to_orders.sql`).
   - `Product.java`: Add `@Version @Column(name = "version", nullable = false) private Long version = 0L;`.
2. **Why `@Version` Alone Is Insufficient (and How to Fix It):**
   - Current `AdminProductService.updateProduct(productId, request)` fetches a fresh `Product` inside its transaction (`line 174`) and calls `product.setStockQuantity(request.getStockQuantity())` (`line 210`). Without comparing against the version originally read by the admin client, Hibernate sees no version mismatch and silently overwrites concurrent checkout deductions!
   - **Complete Fix:**
     1. Expose `private Long version;` in `AdminProductDto` (`toAdminDto` maps `product.getVersion()`).
     2. Add `private Long version;` to `UpdateProductRequest`.
     3. In `AdminProductService.updateProduct()`:
        - Require/check `request.getVersion()`: if `request.getVersion() != null && !Objects.equals(product.getVersion(), request.getVersion())`, throw `ObjectOptimisticLockingFailureException(Product.class, productId)` (mapped by `GlobalExceptionHandler` to `409 Conflict`).
        - **Also:** Make `request.getVersion()` `@NotNull` (or provide a documented deprecation transition if external callers exist — check `AdminProductControllerTest` / frontend). Since no admin product edit UI exists yet in `frontend/src/app/admin/` (`products` page does not exist in `frontend/src/app/admin/`), making `version` required (`@NotNull`) on `PUT /api/admin/products/{productId}` (or checking `if (request.getVersion() == null)` -> decision item) immediately closes the blind overwrite gap!
     4. **Dedicated Delta-Based Inventory Adjustment Endpoint:** Add `PATCH /api/admin/products/{productId}/stock` (accepting `{ delta: Integer, expectedVersion: Long, reason: String }` with `findByIdForUpdate` pessimistic lock + version check + `InventoryMovement` audit record) so warehouse restocks/corrections never risk overwriting in-flight order deductions via stale absolute `stockQuantity` form payloads!
     5. **Verify all other `Product` mutation paths:**
        - Inspected all callers (`OrderService`, `AdminProductService`, `ProductRepository`): **zero** JPQL `@Modifying` bulk updates or native SQL updates exist on `Product`; all mutations go through JPA managed entities and will automatically increment and enforce `@Version`.
        - Update `GlobalExceptionHandler.handleOptimisticLockConflict` (`line 201`) from order-specific `"تم تعديل الطلب..."` to generic `"تم تعديل السجل بواسطة مستخدم أو عملية أخرى، يرجى تحديث الصفحة والمحاولة مرة أخرى"` (preserving HTTP `409`).
     6. **Retry Policy:** Admin `PUT`/`PATCH` conflicts must **never** auto-retry blindly — return `409` so the admin refreshes current `stockQuantity`, `reservedQuantity`, and `version`. Checkout `OrderService` uses `PESSIMISTIC_WRITE` (`findByIdForUpdate`), which serializes row writes in PostgreSQL without `OptimisticLockException` between checkouts; if an admin edits metadata concurrently with checkout, the admin gets `409` and refreshes rather than checkout failing.

### 7.5 `SEC-03` — Bounded Caffeine Rate Limiter (Eliminating Fail-Open at 50,000 Entries)
1. **Dependency (`backend/pom.xml`):**
   - Add `com.github.ben-manes.caffeine:caffeine` (version managed by `spring-boot-starter-parent:3.3.4`).
2. **Caffeine Architecture in `RateLimitFilter.java`:**
   - Replace single `ConcurrentHashMap<String, RateLimitEntry>` and the manual `@Scheduled` `cleanupExpiredEntries()` loop with **isolated per-bucket Caffeine `Cache<String, WindowCounter>` instances**, e.g.:
     - `authCache` (`maximumSize = 50_000`, `expireAfterWrite = 2 minutes`)
     - `orderCreateCache` (`maximumSize = 50_000`, `expireAfterWrite = 11 minutes`)
     - `orderLookupCache` (`maximumSize = 50_000`, `expireAfterWrite = 2 minutes`)
     - `expensiveCache` (`maximumSize = 20_000`, `expireAfterWrite = 2 minutes`)
   - **Why per-bucket caches?** Flooding `/api/orders/lookup` with 100k rotating IPs can never evict rate-limit state for `/api/orders/guest` or `/api/auth/login`.
   - **Atomic Counter Operations:** Use `cache.get(key, k -> new WindowCounter(now))` and synchronize/CAS reset on expired window inside `WindowCounter` (`AtomicLong` / `synchronized` short critical section) so increments are thread-safe without race conditions.
   - **Eviction & Capacity Behavior (Preventing Eviction Bypass):**
     - Remove the `if (size >= MAX_TRACKED_IPS) return null;` fail-open branch completely!
     - Caffeine's Window TinyLFU admission filter keeps high-frequency keys (active attackers) in the cache while rejecting/evicting one-hit cold keys, preventing a distributed flood from resetting an active attacker's counter.
     - Add a **global emergency pressure valve** (e.g., if `estimatedSize` hits capacity AND new-key admission churn exceeds threshold per second, apply a stricter shared fallback bucket / `429` or Nginx `limit_req_zone` at the edge!).
   - **Observability / Metrics:** Enable `.recordStats()` on Caffeine caches and bind/log hit/eviction/rejection metrics via `MeterRegistry` (if available) + structured `WARN` logs on threshold breach.
   - **Multi-Instance & Redis Evaluation:**
     - Current deployment (`backend/deploy/compose.prod.yml`) runs **1 backend container** (`varellion-backend-prod`) behind **1 Nginx proxy** (`172.28.0.10`). Therefore, **Redis is NOT required right now** and adding Redis would introduce unnecessary operational complexity and network hop latency.
     - **Architectural trigger for Redis:** The moment VARELLION scales to `>= 2` backend replicas (or serverless horizontal auto-scaling), local Caffeine limits multiply by N replicas; at that milestone, swap the `RateLimitStore` interface to Redis + Bucket4j / Lua atomic sliding-window script. Designing a clean `RateLimitStore` interface now makes that future swap zero-friction.

### 7.6 `SEC-04` — Rate Limiting on Order Creation & COD Conversion Endpoints
1. **Protected Endpoints & HTTP Methods:**
   - `POST /api/orders/guest` (unauthenticated guest checkout — highest spam/inventory-drain risk)
   - `POST /api/orders` (authenticated checkout)
   - `POST /api/orders/convert-to-cod` (public `permitAll()` endpoint — currently unthrottled)
   - Keep `GET /api/orders/my-orders` and `GET /api/orders/{orderNumber}` excluded from strict checkout limits.
2. **Layered Rate-Limit Policy (Addressing CGNAT False Positives & Proxy Rotation):**
   - **Layer 1 — Pre-Auth IP Limit (`RateLimitFilter`, runs before `JwtAuthenticationFilter`):**
     - `POST /api/orders/guest`: `5 requests / 10 minutes` per resolved client IP (`ClientIpResolver`).
     - `POST /api/orders`: `15 requests / 10 minutes` per IP (higher IP ceiling to protect shared Egyptian mobile CGNAT/office Wi-Fi where multiple authenticated users share 1 IP, while Layer 2 strictly caps each account!).
     - `POST /api/orders/convert-to-cod`: `10 requests / 10 minutes` per IP.
   - **Layer 2 — Post-Auth User & Payload Phone Limit (`OrderThrottleInterceptor` / Service-level limiter, running after `JwtAuthenticationFilter`):**
     - For `POST /api/orders` (authenticated): `5 requests / 10 minutes` per authenticated `userEmail` / `userId`.
     - For `POST /api/orders/guest`: `3 requests / 10 minutes` per normalized `customerPhone` (`OrderService.normalizeEgyptianPhone`) to stop distributed proxy rotation targeting the same victim's phone number or repeating bogus submissions!
     - **Interaction with `IdempotencyService`:** Check `Idempotency-Key` replay *or* allow enough headroom (`5 / 10 min`) so legitimate double-clicks/network retries aren't penalized, while fresh bogus orders are blocked. Even better: `IdempotencyService` replays don't reserve extra stock, and authenticated/guest limits should be documented as `5 orders per 10 minutes`.
3. **Standardized 429 Response & Headers:**
   - Include `Retry-After: <seconds>` (e.g. remaining seconds in window), `X-RateLimit-Limit`, `X-RateLimit-Remaining: 0`, and JSON body matching `ErrorResponse` (`status`, `error`, `message`, `path`, `timestamp`).
4. **Nginx Edge Defense (`backend/deploy/nginx.conf`):**
   - Recommend complementary Nginx `limit_req_zone` (`binary_remote_addr`, e.g., `10r/s` burst `20` globally and tighter burst on `/api/orders/guest`) as L7 flood protection ahead of Spring Boot.

### 7.7 `BRAND-01` — Data-Driven, Honest Product Specifications & Brand Messaging
1. **Structured Product Specifications (`public.products.specifications`):**
   - Add `specifications JSONB NOT NULL DEFAULT '[]'::jsonb` to `public.products` (plus grant `SELECT` on `specifications` to `anon, authenticated` in PostgREST, matching `V14` column-level grants!).
   - Define `ProductSpecificationItem` (`labelAr`, `labelEn`, `valueAr`, `valueEn`) mapped cleanly to `ProductDto`, `AdminProductDto`, `CreateProductRequest`, and `UpdateProductRequest`.
2. **Frontend `ProductDetailClient.tsx` Remediation:**
   - Delete lines `337-384`'s hardcoded `isWatch` / non-watch fabricated rows (`Sapphire Crystal`, `Miyota Precision Quartz`, `316L Stainless Steel`, `3ATM`, `Full-Grain Leather`, `RFID Blocking`, `تصميم وتجميع فاخر معتمد في القاهرة (Cairo Origin)`, `صناعة يدوية فاخرة في ورش القاهرة (Cairo Origin)`).
   - Render the technical specifications table dynamically from `product.specifications` when non-empty.
   - When `product.specifications` is empty (or beneath the specs table), display **verified store quality-control assurance only** (subject to business confirmation — see Section 14), e.g., `"يتم فحص المنتجات ومراجعة جودتها في القاهرة قبل الشحن."`, alongside verified SKU/category metadata and existing inspection-before-payment / 14-day return policy banners.
3. **Seed Data & Mock Data Audit (`V9__seed_catalog_products.sql` & `mockProducts.ts`):**
   - **Do NOT edit `V9__seed_catalog_products.sql`** (historical migration is already applied — rule #1/#2!).
   - Instead, in a new forward-only migration (once business owner confirms true specs of the 6 seeded SKUs), update `description_ar`, `description_en`, and `specifications` for `categories` (`watches`) and affected `products` (`a0000000-...-0001`, `0002`, `0003`, `b0000000-...`, `c0000000-...`) so zero unverified Sapphire Crystal or Cairo-manufacturing claims remain in DB or `mockProducts.ts`.
   - Update `frontend/src/__tests__/seo/milestone2-challenge.test.tsx` to supply `specifications` in test fixtures and add regression assertions banning `"ورش القاهرة"` / `"Cairo Origin"` / unverified `"Sapphire Crystal"`.

### 7.8 `SEC-05` — PostgREST Least-Privilege Hardening (`customers`, `customer_addresses`, `orders`, `order_items`)
1. **Verify Backend Connection Role First (Critical Pre-Check):**
   - Spring Boot connects via `SPRING_DATASOURCE_URL` (`aws-0-eu-west-1.pooler.supabase.com:6543`) as the configured PostgreSQL role (standard Supabase `postgres` / `postgres.<ref>`), which is table owner / `BYPASSRLS` and does **not** inherit from `anon` or `authenticated`.
   - **Zero assumptions:** Before applying the migration, run read-only privilege checks (`SELECT current_user, session_user;` and `pg_auth_members`) on target Supabase DB to confirm `SPRING_DATASOURCE_USERNAME` is not a member of `authenticated` or `anon`.
2. **Audit of Remaining PostgREST Surface:**
   - `public.customers`: `V1` already revoked `anon`; still has `GRANT SELECT, UPDATE(full_name, phone_number) TO authenticated`.
   - `public.customer_addresses`: `V1` already revoked `anon`; still has `GRANT SELECT, INSERT, UPDATE, DELETE TO authenticated`.
   - `public.orders` & `public.order_items`: `V5` revoked `INSERT, UPDATE, DELETE` from `anon, authenticated`, leaving `SELECT` (and not explicitly revoking `SELECT` from `anon` / `authenticated` or `PUBLIC`).
   - `public.categories` & `public.product_images`: `V2` grants `SELECT` to `anon, authenticated` (intended for public catalog reads; keep `SELECT` or restrict `categories` to `is_active = true` only if desired — keep unchanged unless requested to avoid breaking public Supabase queries if any).
   - `public.set_updated_at()` (`V2:14`): Publicly executable by default in PostgreSQL unless revoked (`REVOKE ALL ON FUNCTION public.set_updated_at() FROM PUBLIC, anon, authenticated;` — optional hardening, safe since triggers run as table/trigger context when needed).
3. **Forward-Only Migration:**
   - Revoke `ALL` on `public.customers`, `public.customer_addresses`, `public.orders`, `public.order_items` from `PUBLIC, anon, authenticated`.
   - Keep `GRANT ALL` to `service_role` (if role exists, matching `V14` pattern) and preserve `postgres` owner access so Spring Boot JDBC operations are 100% unaffected.
   - Notify PostgREST (`PERFORM pg_notify('pgrst', 'reload schema');`).
   - Confirm all customer profile, address, cart, and order flows in the frontend go exclusively through Spring Boot REST APIs (`/api/customers/**`, `/api/orders/**`, `/api/cart/**`) — verified: zero Supabase PostgREST client SDK imports exist in `frontend/src/`.

---

## 8. Database Migration Plan

> **Important Sequencing Note:** `V14__secure_postgrest_product_exposure.sql` already exists on disk. All new migrations MUST start at **`V15`** and follow strict forward-only discipline (`V1`–`V14` MUST NOT be edited).

### Migration Sequence Overview
1. **`V15__add_payment_method_and_shipped_at_to_orders.sql`** (`ORD-02` + `INV-01` support)
   - **Tables / Columns Affected:** `public.orders` (`payment_method VARCHAR(30)`, `shipped_at TIMESTAMPTZ`).
   - **Constraints & Indexes:**
     - `CHECK (payment_method IN ('CASH_ON_DELIVERY', 'CARD', 'INSTAPAY', 'VODAFONE_CASH', 'UNKNOWN'))`
     - `DEFAULT 'CASH_ON_DELIVERY'` + `NOT NULL` (after backfill)
     - Optional index `idx_orders_payment_method ON public.orders(payment_method)`
   - **Data Migration:**
     - Backfill `payment_method` deterministically from `admin_notes` where `"طريقة الدفع: CASH_ON_DELIVERY"` or `"طريقة الدفع المطلوبة: <ENUM>"` appears; set all other historical rows to `'UNKNOWN'` (no fabricated COD assumptions).
     - Backfill `shipped_at` from `MIN(osh.created_at)` in `public.order_status_history` where `osh.new_status = 'SHIPPED'` (and fallback `updated_at` if status is `SHIPPED`/`DELIVERED`/`RETURNED`/`EXCHANGED` with missing history).
   - **Rollback Limitations:** Dropping columns loses backfilled metadata; additive `ADD COLUMN IF NOT EXISTS` is safe with zero downtime (`ACCESS EXCLUSIVE` metadata-only lock in PG 11+ when adding nullable column, followed by batched or low-volume `UPDATE` + `NOT VALID` / `VALIDATE CONSTRAINT`).
   - **Production Risks:** `UPDATE public.orders` before `SET NOT NULL` acquires row locks; for small/medium order volume it completes in milliseconds, for large tables do batched updates + `CHECK ... NOT VALID` then `VALIDATE CONSTRAINT`.
   - **Verification SQL:**
     ```sql
     SELECT payment_method, COUNT(*) FROM public.orders GROUP BY payment_method;
     SELECT COUNT(*) FROM public.orders WHERE payment_method IS NULL; -- Must be 0
     ```

2. **`V16__add_inventory_movements_and_return_receipts.sql`** (`INV-01` + `INV-02` audit ledger)
   - **Tables Created:** `public.return_receipts`, `public.return_receipt_items`, `public.inventory_movements`.
   - **Indexes & Constraints:**
     - `return_receipts.idempotency_key VARCHAR(128) UNIQUE`
     - `return_receipt_items` FKs to `return_receipts`, `order_items`, `products`, with `CHECK (accepted_sellable_qty >= 0 AND damaged_qty >= 0 AND accepted_sellable_qty + damaged_qty > 0)`
     - `inventory_movements` FKs to `products`, `orders`, `return_receipts`, `users(id)`, with `movement_type` `CHECK` constraint and index `(product_id, created_at DESC)`, `(order_id)`.
     - Enable RLS + `REVOKE ALL FROM PUBLIC, anon, authenticated` on all 3 new tables (so PostgREST never exposes internal warehouse ledgers!).
   - **Rollback Limitations:** Dropping new tables loses movement history; forward-only additive migration has zero impact on existing tables.
   - **Verification SQL:**
     ```sql
     SELECT tablename, rowsecurity FROM pg_tables
     WHERE schemaname = 'public' AND tablename IN ('return_receipts', 'return_receipt_items', 'inventory_movements');
     ```

3. **`V17__add_version_and_specifications_to_products.sql`** (`CAT-01` + `BRAND-01`)
   - **Tables / Columns Affected:** `public.products` (`version BIGINT NOT NULL DEFAULT 0`, `specifications JSONB NOT NULL DEFAULT '[]'::jsonb`).
   - **PostgREST Grants Alignment (Interaction with `V14`):**
     - `V14` granted column-level `SELECT` on `public.products` to `anon, authenticated`. Adding `specifications` requires explicitly granting `SELECT (specifications)` on `public.products` to `anon, authenticated` (while keeping `version`, `cost_price`, `stock_quantity`, `reserved_quantity` ungranted!) and notifying `pgrst` (`reload schema`).
   - **Data Migration (Pending Business Approval for `BRAND-01`):**
     - Populate verified `specifications` JSONB and cleanse unverified Sapphire Crystal copy in `public.categories` / `public.products` ONLY after business sign-off on actual SKU specs (can be split into `V19__cleanse_product_specs_data.sql` once confirmed so `CAT-01` is not blocked by copy review!).
   - **Production Risks:** `ADD COLUMN ... NOT NULL DEFAULT ...` in PostgreSQL 11+ is a fast metadata-only operation without table rewrite.
   - **Verification SQL:**
     ```sql
     SELECT column_name, data_type, is_nullable FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'products' AND column_name IN ('version', 'specifications');
     ```

4. **`V18__revoke_excessive_postgrest_authenticated_grants.sql`** (`SEC-05`)
   - **Tables Affected:** `public.customers`, `public.customer_addresses`, `public.orders`, `public.order_items`.
   - **Action:**
     - `REVOKE ALL ON TABLE public.customers, public.customer_addresses, public.orders, public.order_items FROM PUBLIC, anon, authenticated;`
     - `GRANT ALL ON TABLE ... TO service_role;` (if `service_role` exists, preserving Supabase admin tooling).
     - `PERFORM pg_notify('pgrst', 'reload schema');`
   - **Production Risks:** Low if Spring Boot connects as `postgres` / pooler owner role; **CRITICAL** pre-check required to verify `SPRING_DATASOURCE_USERNAME` does not depend on `authenticated` privileges.
   - **Verification SQL:**
     ```sql
     SELECT grantee, table_name, privilege_type
     FROM information_schema.role_table_grants
     WHERE table_schema = 'public'
       AND table_name IN ('customers', 'customer_addresses', 'orders', 'order_items')
       AND grantee IN ('anon', 'authenticated', 'PUBLIC');
     -- Expected: 0 rows
     ```

*(Note on `V17` split: Separating `BRAND-01` data cleansing into `V19__update_verified_product_descriptions_and_specs.sql` allows `CAT-01` schema locking to ship immediately without waiting for product-by-product catalog verification.)*

---

## 9. Cross-Issue Analysis

### 9.1 Required Interaction Matrix
1. **`INV-01 + INV-02` (Preventing Double Stock Restoration & Reservation Release):**
   - `INV-02` only acts on `PENDING_CUSTOMER_CONFIRMATION` orders and **only** decrements `reserved_quantity` (`stock_quantity` untouched), transitioning them to terminal `EXPIRED`.
   - `INV-01` **rejects** `EXPIRED` and pre-shipment `CANCELLED` orders (using `shipped_at != null` / `SHIPPED` history check). Therefore, an expired reservation can **never** be restocked into `stock_quantity`, and a shipped order can **never** be processed by the expiration job.
2. **`INV-01 + CAT-01` (Restocking vs Admin Product Edits):**
   - Both `ReturnReceiptService.restockOrderItems` (`findByIdForUpdate`) and `AdminProductService.updateProduct` mutate `public.products` through JPA-managed entities.
   - Because `Product` has `@Version`, when `restockOrderItems` increments `stock_quantity` (or `OrderService` increments `reserved_quantity`), PostgreSQL + Hibernate increment `products.version`. Any admin form holding a stale `version` receives HTTP `409 Conflict` instead of overwriting the restocked quantity.
   - Furthermore, adding a delta-based `PATCH /api/admin/products/{id}/stock` endpoint with `PESSIMISTIC_WRITE` + `expectedVersion` prevents admins from clobbering concurrent restocks even when adjusting stock.
3. **`INV-02 + SEC-04` (Stopping Order Spam from Exhausting Inventory Reservations):**
   - Without `SEC-04`, bots can spam `POST /api/orders/guest` and lock 100% of `reserved_quantity` in minutes; even a 15-minute `INV-02` cron only clears orders after 24 hours (`ORDER_RESERVATION_HOURS`).
   - Combining `SEC-04` (IP + normalized-phone throttling on `/api/orders/guest` and user-keyed throttling on `/api/orders`) with `INV-02` (automated 24h expiry cleanup) bounds both attack velocity and maximum lock duration.
4. **`SEC-03 + SEC-04` (Ensuring Endpoint Rate Limits Cannot Bypass Global Protections):**
   - Giving checkout its own dedicated bounded Caffeine caches in `RateLimitFilter` (`SEC-03`) ensures that flooding `/api/auth` or `/api/orders/lookup` with 50,000+ spoofed/botnet IPs cannot evict or fail-open the checkout rate-limit buckets (`SEC-04`).
   - Ensuring `RateLimitFilter` runs before `JwtAuthenticationFilter` protects CPU/DB from unauthenticated floods, while a post-auth `OrderThrottleInterceptor` enforces user-ID limits on `POST /api/orders` after JWT validation.
5. **`ORD-02 + Historical Orders` (Accurate Historical Payment Data Without Fabrication):**
   - `V15` parses deterministic `"طريقة الدفع..."` markers in `admin_notes` and explicitly assigns `'UNKNOWN'` where no authoritative record exists.
   - `OrderResponseDto` and frontend UI (`OrderTrackingCard`, `checkout/success`, `admin/orders`) must treat `'UNKNOWN'` distinctly so neither admins nor couriers mistake an unknown historical order for `'CASH_ON_DELIVERY'` or `'CARD'`.
6. **`SEC-05 + Backend Database Access` (Zero Regression on Spring Boot):**
   - `SEC-05` (`V18`) revokes privileges strictly from `PUBLIC`, `anon`, and `authenticated`. Because Spring Boot connects via `SPRING_DATASOURCE_USERNAME` (privileged Postgres pooler role) and never relies on Supabase PostgREST or `auth.uid()`, all `CustomerService`, `CartService`, and `OrderService` flows continue functioning normally — verified via privilege inspection SQL and integration tests.
7. **Unified Inventory Accounting Model:**
   - Every mutation to `stock_quantity` or `reserved_quantity` flows exclusively through locked JPA transactions (`findByIdForUpdate` in ascending `UUID` order), updates `products.version`, enforces `0 <= reserved_quantity <= stock_quantity`, and writes an immutable `inventory_movements` audit row.

### 9.2 Additional Bugs Discovered During Investigation
| Discovery | Location | Severity | Description |
|---|---|---|---|
| **Broken Test in Working Tree** | `ProductControllerTest.java:81` vs `ProductController.java:35` | **High (CI Blocker)** | `ProductControllerTest` stubs the 5-arg `getProducts(...)` overload while `ProductController` now calls the 6-arg overload (`inStock`), causing `mvn test` to fail (`500` instead of `200`). Must be fixed before/with Phase 1 so CI is green. |
| **`PaymentMethod` Contract Mismatch** | `VARELLION_AUDIT_REPORT.md:242` vs `frontend/src/types/index.ts:185` | **High** | Audit report suggested `ONLINE_CARD`, while the entire frontend & test suite uses `CARD`. Using `ONLINE_CARD` would break Paymob checkout initiation. |
| **Unused Config Property** | `application.properties:74` vs `OrderService.java:250` & `OrderReservationService.java:28` | **Low** | `varellion.store.reservation-hours` is configured in `application.properties` and `compose.prod.yml` but hardcoded as `24` in Java. |
| **Order-Specific Conflict Message** | `GlobalExceptionHandler.java:201` | **Low** | Optimistic lock handler hardcodes `"تم تعديل الطلب..."` even when triggered by `Product` (or future `Category`) version conflicts. |
| **`application-test.properties` vs Flyway** | `backend/src/test/resources/application-test.properties:17` | **Medium** | `spring.flyway.enabled=false` in tests means Flyway migrations are never verified automatically in CI (`mvn test`), creating schema drift risk between Hibernate entities and `V1..V18`. |
| **In-Memory `IdempotencyService` Bounds** | `IdempotencyService.java:42` | **Low (P2/Future)** | `IdempotencyService` uses an unbounded `ConcurrentHashMap` cleaned only on incoming requests; outside P1 scope, but noted for future Caffeine migration. |

---

## 10. Security Considerations

1. **Authorization:** `POST /api/admin/orders/{orderNumber}/return-receipt` and `PATCH /api/admin/products/{productId}/stock` MUST enforce `@PreAuthorize("hasRole('ADMIN')")` at both controller and `SecurityConfig` (`/api/admin/**`) layers.
2. **Idempotency Persistence (`INV-01`):** Warehouse restocking MUST persist `idempotency_key` in PostgreSQL (`UNIQUE` constraint on `return_receipts`) rather than in-memory `IdempotencyService`, preventing double-restocking across server restarts.
3. **Trusted Proxy Integrity (`SEC-03`/`SEC-04`):** `ClientIpResolver` already validates `APP_TRUSTED_PROXIES` right-to-left (`X-Forwarded-For`); ensure `RateLimitFilter` never bypasses `ClientIpResolver` and `nginx.conf` preserves `X-Forwarded-For` / `X-Real-IP`.
4. **Input Validation (`ORD-02`):** Replace free-text `String paymentMethod` in `CreateOrderRequest` with strict enum/allowlist validation rejecting `'UNKNOWN'` and arbitrary payloads.
5. **PostgREST Exposure (`INV-01`, `BRAND-01`, `SEC-05`):**
   - New tables (`return_receipts`, `return_receipt_items`, `inventory_movements`) MUST have RLS enabled and `REVOKE ALL FROM PUBLIC, anon, authenticated`.
   - `public.products.version` MUST NOT be granted to `anon` or `authenticated` in PostgREST; only `specifications` is added to public column-level `SELECT`.
   - Re-verify `public.users`, `public.customers`, `public.customer_addresses`, `public.orders`, `public.order_items`, `public.carts`, `public.cart_items` have zero `anon`/`authenticated` grants.

---

## 11. Testing Strategy

### 11.1 Unit Tests
| Target | Test Case | Expected Result |
|---|---|---|
| `INV-01` | `ReturnReceiptServiceTest`: reject return receipt on `PENDING`, `CONFIRMED`, `PREPARING`, `EXPIRED`, `SHIPPED`, `DELIVERY_FAILED`, `DELIVERED`, and pre-shipment `CANCELLED` (`shippedAt == null`). | Throws `BusinessException` (400); `productRepository.save` and `inventoryMovementRepository.save` never called. |
| `INV-01` | `ReturnReceiptServiceTest`: partial return + damaged units (`qty=3`, `sellable=1`, `damaged=1`). | `stockQuantity` increments by `1` (not `2`); 2 `InventoryMovement` rows (`RETURN_RESTOCKED +1`, `RETURN_DAMAGED 0`) persisted. |
| `INV-01` | `ReturnReceiptServiceTest`: cumulative over-return check (`prior=2`, `new=2`, `ordered=3`). | Throws `BusinessException` (400); zero stock change. |
| `INV-02` | `OrderReservationServiceTest`: expiration cutoff boundary (`now == deadline` vs `deadline + 1s`, `reservationHours` from config). | Only orders with `confirmationDeadline <= now` are selected. |
| `ORD-02` | `OrderServiceTest`: `createOrder` with `CARD`, `INSTAPAY`, `VODAFONE_CASH`, `CASH_ON_DELIVERY`, `null` (defaults COD), and invalid/`UNKNOWN` (rejected). | Valid methods persist on `Order` and map into `OrderResponseDto` on `mapToDto()` without polluting `adminNotes`. |
| `CAT-01` | `AdminProductServiceTest`: `updateProduct` with stale `version` vs matching `version`. | Stale `version` throws `ObjectOptimisticLockingFailureException` (HTTP 409 via `GlobalExceptionHandler`); matching `version` succeeds. |
| `SEC-03` | `RateLimitFilterTest`: insert `60,000` distinct IPs into bounded Caffeine cache, then send `21st` request from an active attacker IP. | Does **not** fail open; active attacker still receives `429 Too Many Requests` and memory stays bounded. |
| `SEC-04` | `RateLimitFilterTest`: `POST /api/orders/guest` (`6th` request in 10m), `POST /api/orders/convert-to-cod` (`11th` request), `GET /api/orders/my-orders`. | `429` with `Retry-After` header on guest checkout / COD conversion; `GET` endpoints unaffected. |
| `BRAND-01` | `ProductDetailClient.test.tsx` / `milestone2-challenge.test.tsx`: render watch & leather product with and without `specifications`. | Zero occurrences of `"ورش القاهرة"`, `"Cairo Origin"`, or unverified `"Sapphire Crystal"`; renders only `product.specifications` when provided. |

### 11.2 Integration Tests
| Target | Test Case | Expected Result |
|---|---|---|
| `INV-01` | `ReturnReceiptIntegrationTest` (`@SpringBootTest` + MockMvc): `SHIPPED -> RETURNED` then `POST /api/admin/orders/{num}/return-receipt` with `Idempotency-Key`. | First call returns `200/201`, increments `stockQuantity`, writes `inventory_movements`; replay with same `Idempotency-Key` returns same receipt without double-incrementing. |
| `INV-02` | `ExpiredReservationIntegrationTest`: seed 3 `PENDING_CUSTOMER_CONFIRMATION` orders (2 expired >24h, 1 active <24h) + 1 `CONFIRMED` >24h; invoke `cancelExpiredReservations()`. | Only the 2 expired pending orders transition to `EXPIRED` with `OrderStatusHistory` + `InventoryMovement`; `reservedQuantity` decreases accurately; active & confirmed orders untouched. |
| `INV-02` | Partial failure isolation: one expired order has corrupted/locked state while second is valid. | Valid order still expires cleanly; failure logged without rolling back valid order. |
| `ORD-02` | `OrderPaymentPersistenceIntegrationTest`: create `CARD` order, fetch via `GET /api/orders/{num}`, `GET /api/admin/orders`, and `GET /api/orders/track`, then call `POST /api/orders/convert-to-cod`. | All `GET` endpoints return `CARD` before conversion and `CASH_ON_DELIVERY` after conversion. |
| `SEC-04` | `OrderThrottleIntegrationTest`: authenticated user places 5 orders on `POST /api/orders`, 6th fails with `429` (`Retry-After`), while a different user on the same CGNAT IP succeeds. | Account isolation works; CGNAT false positives prevented. |
| `SEC-05` & Migrations | Flyway + PostgreSQL (Testcontainers PostgreSQL 17 or Supabase staging verification): apply `V1`–`V18` cleanly from empty DB and query `information_schema.role_table_grants` / `has_table_privilege('authenticated', ...)`. | All migrations succeed with `validate-on-migrate=true`; `anon` and `authenticated` have `false` privilege on `customers`, `customer_addresses`, `orders`, `order_items`, `return_receipts`, `inventory_movements`, while backend datasource executes CRUD successfully. |

### 11.3 Concurrency Tests
| Target | Test Case | Expected Result |
|---|---|---|
| `CAT-01` | `ProductOptimisticLockConcurrencyTest`: Admin reads `Product (stock=10, version=0)`. Checkout thread buys `2` (`reserved=2, version=1`). Admin submits `PUT` with `version=0`. | Admin `PUT` fails with HTTP `409 Conflict`; `reservedQuantity` remains `2` and `stockQuantity` remains `10`. |
| `INV-01` | `ReturnReceiptConcurrencyTest`: 5 concurrent threads submit `POST /return-receipt` (different idempotency keys) for the same 1-unit returned order. | Exactly 1 thread succeeds and increments `stock_quantity` by `1`; 4 threads fail with `400 BusinessException` (over-return prevented). |
| `INV-02` | `ExpiredReservationConcurrencyTest`: 2 scheduler threads run `cancelExpiredReservations()` simultaneously on the same batch of expired orders. | Each expired order transitions once; `reserved_quantity` decrements exactly once (`>= 0`, never negative or double-released). |
| `INV-01 + CAT-01` | Concurrent warehouse restock + admin stock patch on same product. | Serialized cleanly without lost updates; `stock_quantity` equals `initial + restock + delta`. |

### 11.4 Regression Tests
- Re-run full Backend (`mvn test -B` including `OrderConcurrencyDeadlockIntegrationTest`, `OrderControllerTest`, `OrderSecurityIntegrationTest`, `AuthServiceTest`, `AuthControllerTest`, `AdminOrderControllerTest`, `ProductControllerTest`) -> 100% pass, 0 failures.
- Re-run full Frontend (`npm run type-check && npm run lint && npm test`) -> 100% pass.

---

## 12. Phased Implementation Roadmap

### Phase 0: Baseline Test Green-Up (Pre-Requisite)
- **Task P0-01** (`Priority: Blocker`)
  - **Problem:** Existing uncommitted `ProductController.java:35` change broke `ProductControllerTest.shouldReturnProducts`.
  - **Files:** `backend/src/test/java/com/varellion/store/catalog/ProductControllerTest.java:81`
  - **Approach:** Update stubbing to 6-argument `getProducts(..., null, 0, 20)` and add an explicit `inStock` test case.
  - **Verification:** `cd backend && mvn test -Dtest=ProductControllerTest` -> 4/4 pass.

### Phase 1: Inventory Correctness, Locking & Reservation Lifecycle (`CAT-01`, `INV-02`, `INV-01`)
*(Ordered so `V15`/`V16`/`V17` establish `shipped_at`, `inventory_movements`, `return_receipts`, and `products.version` before services mutate inventory.)*

- **Task P1-01: Schema & Optimistic Locking on `Product` (`CAT-01`)**
  - **Priority:** `P1` | **Migration:** `V17__add_version_and_specifications_to_products.sql` (or split `specifications` if desired)
  - **Files:** `Product.java`, `AdminProductDto.java`, `UpdateProductRequest.java`, `AdminProductService.java`, `AdminProductController.java`, `GlobalExceptionHandler.java:194-205`
  - **Approach:** Add `version` column (`BIGINT NOT NULL DEFAULT 0`) + `@Version`; expose `version` in `AdminProductDto`; validate `request.getVersion()` in `updateProduct`; add `PATCH /api/admin/products/{productId}/stock` delta endpoint with `findByIdForUpdate`; generalize `GlobalExceptionHandler` 409 message.
  - **Dependencies:** Task P0-01.
  - **Risks:** Existing callers of `PUT /api/admin/products/{id}` omitting `version` if `version` is `@NotNull` (mitigate by confirming admin product client contract or allowing optional `version` only when `stockQuantity` is unchanged — see Section 14).
  - **Acceptance Criteria:** Stale `version` returns `409 Conflict`; concurrent checkout deduction cannot be overwritten by stale admin edit.
  - **Verification:** `mvn test -Dtest=AdminProductServiceTest,GlobalExceptionHandlerTest,ProductOptimisticLockConcurrencyTest`.

- **Task P1-02: Scheduled Expired Reservation Cleanup (`INV-02`)**
  - **Priority:** `P1` | **Migration:** Uses `V5` index `idx_orders_confirmation_deadline` + `V16` `inventory_movements`
  - **Files:** `OrderReservationService.java`, `OrderRepository.java`, `OrderService.java:250`, `application-test.properties`
  - **Approach:** Inject `varellion.store.reservation-hours`; implement `cancelExpiredReservations()` using bounded loop (`FOR UPDATE SKIP LOCKED` on PostgreSQL, safe fallback/Testcontainers verification) releasing `reservedQuantity`, transitioning to `EXPIRED`, logging `OrderStatusHistory` (`actorId=null`) and `InventoryMovement` (`RESERVATION_EXPIRED`); schedule via `@Scheduled(cron = "${varellion.store.reservation-cleanup-cron:0 */15 * * * *}")` with property toggle.
  - **Dependencies:** `V16` (if writing `inventory_movements`).
  - **Risks:** H2 `SKIP LOCKED` syntax differences in test suite; HikariCP pool saturation if batch size unbounded.
  - **Acceptance Criteria:** Orders >24h in `PENDING_CUSTOMER_CONFIRMATION` auto-expire within 15m; zero double-release under concurrent runners.
  - **Verification:** `mvn test -Dtest=OrderReservationServiceTest,ExpiredReservationIntegrationTest,ExpiredReservationConcurrencyTest`.

- **Task P1-03: Warehouse Return Receipt & Auditable Restocking (`INV-01`)**
  - **Priority:** `P1` | **Migration:** `V15` (`shipped_at`), `V16` (`return_receipts`, `return_receipt_items`, `inventory_movements`)
  - **Files:** `Order.java`, `OrderService.java` (set `shippedAt` on `SHIPPED`), new `ReturnReceipt.java`, `ReturnReceiptItem.java`, `InventoryMovement.java`, repositories, `ReturnReceiptService.java`, `AdminOrderController.java` (`POST /{orderNumber}/return-receipt`), DTOs (`CreateReturnReceiptRequest`, `ReturnReceiptDto`)
  - **Approach:** Require explicit warehouse receipt for `RETURNED`, `EXCHANGED`, or post-shipment `CANCELLED` (`shippedAt != null`); persist DB `idempotency_key`; validate cumulative quantities under pessimistic locks (`Order` then sorted `Product` UUIDs); increment `stockQuantity` only for `acceptedSellableQty`; log `inventory_movements` for both restocked and damaged units. Also log `inventory_movements` in `OrderService.createOrder` and `OrderService.updateOrderStatus` (`RESERVATION_CREATED`, `RESERVATION_RELEASED`, `SHIPMENT_DEDUCTED`) for a complete ledger!
  - **Dependencies:** `V15`, `V16`, Task P1-01 (`Product.@Version`).
  - **Acceptance Criteria:** Pre-shipment cancellations cannot be restocked; duplicate receipt requests are idempotent; partial & damaged returns compute accurate `stockQuantity`.
  - **Verification:** `mvn test -Dtest=ReturnReceiptServiceTest,ReturnReceiptIntegrationTest,ReturnReceiptConcurrencyTest,OrderServiceTest`.

### Phase 2: Database Consistency, Payment Persistence & PostgREST Hardening (`ORD-02`, `SEC-05`)
- **Task P2-01: Persistent `payment_method` Column & Contract Alignment (`ORD-02`)**
  - **Priority:** `P1` | **Migration:** `V15__add_payment_method_and_shipped_at_to_orders.sql`
  - **Files:** `PaymentMethod.java` (new enum), `Order.java`, `CreateOrderRequest.java`, `OrderResponseDto.java`, `OrderService.java`, `frontend/src/types/index.ts`, `frontend/src/components/orders/OrderTrackingCard.tsx`, `frontend/src/app/checkout/success/page.tsx`, `frontend/src/app/admin/orders/page.tsx`
  - **Approach:** Add `payment_method` column with honest backfill (`'UNKNOWN'` when unverified); map `PaymentMethod` on `Order` and `OrderResponseDto`; validate incoming requests; update `convertToCashOnDelivery` to update `order.paymentMethod` cleanly; render `'UNKNOWN'` safely in UI.
  - **Dependencies:** None (runs early via `V15`).
  - **Acceptance Criteria:** `CARD` orders always return `CARD` across all endpoints; legacy unverified orders return `UNKNOWN`, never falsely `CASH_ON_DELIVERY`.
  - **Verification:** `mvn test -Dtest=OrderServiceTest,OrderControllerTest,OrderPaymentPersistenceIntegrationTest` & `cd frontend && npm test`.

- **Task P2-02: Revoke Excessive PostgREST `authenticated` Grants (`SEC-05`)**
  - **Priority:** `P1` | **Migration:** `V18__revoke_excessive_postgrest_authenticated_grants.sql`
  - **Files:** `V18__revoke_excessive_postgrest_authenticated_grants.sql`
  - **Approach:** Pre-verify `SPRING_DATASOURCE_USERNAME` privilege isolation in Supabase; revoke `ALL` on `customers`, `customer_addresses`, `orders`, `order_items` from `PUBLIC, anon, authenticated`; preserve `service_role` and `postgres`; run verification SQL.
  - **Dependencies:** Human/ops verification of live DB datasource role (`Section 14`).
  - **Acceptance Criteria:** `anon` and `authenticated` hold zero table privileges on customer PII and order tables; all Spring Boot API integration tests pass.
  - **Verification:** Privilege inspection SQL + full `mvn test -B`.

### Phase 3: Application Security & Rate Limiting (`SEC-03`, `SEC-04`)
- **Task P3-01: Bounded Caffeine Rate Limiter (`SEC-03`)**
  - **Priority:** `P1` | **Migration:** None
  - **Files:** `backend/pom.xml`, `RateLimitFilter.java`, `application.properties`
  - **Approach:** Add `caffeine` dependency; replace `ConcurrentHashMap` + manual `@Scheduled` cleanup with per-bucket bounded Caffeine caches (`maximumSize`, `expireAfterWrite`, Window TinyLFU); eliminate fail-open `return null` bypass; introduce `RateLimitStore` interface for future Redis swap; add metrics/logging.
  - **Dependencies:** None.
  - **Acceptance Criteria:** Cache size remains bounded under 60k+ rotating IP flood; active attacker IPs continue receiving `429`.
  - **Verification:** `mvn test -Dtest=RateLimitFilterTest`.

- **Task P3-02: Order Creation & COD Conversion Rate Limiting (`SEC-04`)**
  - **Priority:** `P1` | **Migration:** None
  - **Files:** `RateLimitFilter.java`, new `OrderThrottleInterceptor.java` / `WebMvcConfig.java` (post-JWT user & phone limits), `SecurityConfig.java` (if filter ordering adjusted), `backend/deploy/nginx.conf` (advisory edge limit)
  - **Approach:** Enforce `POST /api/orders/guest` IP limit (`5 / 10m`) + normalized phone limit (`3 / 10m`); enforce `POST /api/orders` user-ID limit (`5 / 10m`) + higher CGNAT-safe IP limit (`15 / 10m`); enforce `POST /api/orders/convert-to-cod` IP limit (`10 / 10m`); return `429` with `Retry-After` and `ErrorResponse` JSON.
  - **Dependencies:** Task P3-01.
  - **Acceptance Criteria:** Guest spam blocked at 6th attempt with `429` + `Retry-After`; two authenticated users on same CGNAT IP do not block each other.
  - **Verification:** `mvn test -Dtest=RateLimitFilterTest,OrderThrottleIntegrationTest,OrderSecurityIntegrationTest`.

### Phase 4: Product Content & Brand Compliance (`BRAND-01`)
- **Task P4-01: Data-Driven Product Specifications & Copy Cleansing (`BRAND-01`)**
  - **Priority:** `P1` | **Migration:** `V17` (adds `specifications JSONB` + PostgREST column grant) + optional `V19__cleanse_product_specs_data.sql` (after business spec sign-off)
  - **Files:** `Product.java`, `ProductDto.java`, `AdminProductDto.java`, `CreateProductRequest.java`, `UpdateProductRequest.java`, `ProductService.java`, `AdminProductService.java`, `frontend/src/types/index.ts`, `frontend/src/app/products/[slug]/ProductDetailClient.tsx`, `frontend/src/data/mockProducts.ts`, `frontend/src/__tests__/seo/milestone2-challenge.test.tsx`
  - **Approach:** Replace hardcoded `Sapphire Crystal` and Cairo workshop/origin table rows with dynamic `product.specifications` rendering; display verified Cairo QC inspection wording only after business confirmation.
  - **Dependencies:** Business confirmation of real SKU specs and Cairo QC process (`Section 14`).
  - **Acceptance Criteria:** Zero hardcoded workshop/Cairo-origin/Sapphire strings in `ProductDetailClient.tsx`; specs render strictly from product data.
  - **Verification:** `cd frontend && npm run type-check && npm run lint && npm test` + grep check for prohibited strings.

### Phase 5: Full Regression & Production Verification
- **Task P5-01: End-to-End Verification Gate**
  - Run `cd backend && mvn clean test -B` (including Testcontainers PostgreSQL migration test if Docker enabled, or staging Supabase dry-run).
  - Run `cd frontend && npm run type-check && npm run lint && npm test`.
  - Verify `validate-on-migrate=true` against `prod` profile schema, PostgREST privilege queries (`SEC-05`, `V14`, `V16`), and `nginx -t` if `nginx.conf` is updated.

---

## 13. Acceptance Criteria

1. **Inventory Integrity (`INV-01`, `INV-02`, `CAT-01`):**
   - `RETURNED` / post-shipment `CANCELLED` orders do not alter `stock_quantity` until an admin confirms a physical `return-receipt` with `acceptedSellableQty > 0`.
   - Duplicate/over-quantity return receipts are rejected; `inventory_movements` contains a complete, reconciled audit trail for every stock/reservation change.
   - Expired `PENDING_CUSTOMER_CONFIRMATION` orders transition to `EXPIRED` and release `reserved_quantity` automatically every 15 minutes with zero double-release under concurrency.
   - Concurrent `AdminProductService.updateProduct` against a product modified by checkout fails with HTTP `409 Conflict`.
2. **Payment Integrity (`ORD-02`):**
   - All orders persist `payment_method` in PostgreSQL and return the true stored method on every endpoint; unverified historical orders return `UNKNOWN`.
3. **Security & Abuse Resilience (`SEC-03`, `SEC-04`, `SEC-05`):**
   - `RateLimitFilter` memory is strictly bounded by Caffeine caches with zero fail-open bypass at 50k+ entries.
   - `POST /api/orders`, `POST /api/orders/guest`, and `POST /api/orders/convert-to-cod` enforce `429` + `Retry-After`.
   - PostgREST `anon` and `authenticated` roles have zero privileges on `customers`, `customer_addresses`, `orders`, `order_items`, `return_receipts`, `return_receipt_items`, and `inventory_movements`, and no access to `products.version`.
4. **Brand & Legal Compliance (`BRAND-01`):**
   - Zero unsupported manufacturing, workshop, or Sapphire Crystal claims appear in product UI or unverified copy.
5. **Regression:**
   - 100% pass rate on backend (`mvn test -B`) and frontend (`npm run type-check`, `npm run lint`, `npm test`).

---

## 14. Risks and Unresolved Decisions Requiring Human Approval

| # | Decision / Risk | Why Approval Is Needed | Options |
|---|---|---|---|
| **D1** | **Verify Live `SPRING_DATASOURCE_USERNAME` Role (`SEC-05`)** | If the production DB user is somehow linked to `authenticated`, `V18` could break Spring Boot queries. | Run `SELECT current_user, pg_has_role(current_user, 'authenticated', 'member');` on Supabase before applying `V18`. |
| **D2** | **Verify Real Product Specs & Cairo QC Statement (`BRAND-01`)** | `V9__seed_catalog_products.sql` claims Sapphire Crystal on `VAR-W-EMR-01` and `VAR-W-SKL-03`, and the suggested copy claims Cairo QC inspection before shipping. | Business owner must confirm (a) actual glass/movement specs for each SKU, and (b) whether QC inspection physically happens in Cairo before shipping. |
| **D3** | **Require `version` on `PUT /api/admin/products/{id}` (`CAT-01`)** | Making `UpdateProductRequest.version` `@NotNull` breaks any caller that doesn't send `version`; keeping it optional leaves a partial loophole until all clients send it. | Recommend `@NotNull` now since no admin products UI page exists yet in `frontend/src/app/admin/`. |
| **D4** | **Rate Limit Thresholds & Phone Throttling (`SEC-04`)** | Tight IP limits can block legitimate shoppers behind Egyptian mobile CGNAT. | Confirm candidate limits: Guest `5/10m` per IP + `3/10m` per phone; Auth `5/10m` per user + `15/10m` per IP; COD conversion `10/10m` per IP. |
| **D5** | **`InventoryMovement` for Existing Order Flows (`INV-01`)** | Recording `RESERVATION_CREATED`, `RESERVATION_RELEASED`, and `SHIPMENT_DEDUCTED` inside `OrderService` touches existing order creation/transition paths. | Confirm whether `inventory_movements` should log all order lifecycle stock events immediately (recommended) or only `INV-01`/`INV-02` events first. |
| **D6** | **`pom.xml` `<java.version>` (`17` vs `21`)** | CI & Dockerfile build on JDK 21 while `pom.xml` declares 17. | Keep 17 for compatibility or align `pom.xml` to 21 in a separate chore. |
| **D7** | **H2 vs PostgreSQL Test Coverage for `SKIP LOCKED` & Flyway** | `application-test.properties` disables Flyway and uses H2, so `V15`–`V18` SQL and `FOR UPDATE SKIP LOCKED` aren't exercised by `mvn test` alone. | Approve adding a Testcontainers PostgreSQL profile (if Docker is available in CI) or staging DB verification gate. |

---

## 15. Final Implementation Checklist

- [ ] **Pre-Flight:** Run live DB role check (`D1`) and gather business confirmation on SKU specs + Cairo QC wording (`D2`).
- [ ] **Phase 0:** Fix `ProductControllerTest.shouldReturnProducts` and verify `mvn test -B` is 100% green.
- [ ] **Phase 1A (`CAT-01`):** Write `V17` (`products.version` + `specifications`) -> add `@Version` & DTO/request validation -> add `PATCH /stock` -> run concurrency & unit tests.
- [ ] **Phase 1B (`INV-02`):** Implement `cancelExpiredReservations()` with `FOR UPDATE SKIP LOCKED` & `@Scheduled` -> wire `reservation-hours` property -> run scheduler & concurrency tests.
- [ ] **Phase 1C (`INV-01`):** Write `V15` (`shipped_at`) & `V16` (`return_receipts`, `return_receipt_items`, `inventory_movements`) -> implement `ReturnReceiptService` & `POST /return-receipt` -> run return-receipt & double-restock tests.
- [ ] **Phase 2A (`ORD-02`):** Complete `V15` `payment_method` backfill (`'UNKNOWN'` for unverified) -> add `PaymentMethod` enum & mapping -> update frontend `'UNKNOWN'` display -> run order & frontend tests.
- [ ] **Phase 2B (`SEC-05`):** Write `V18` revoking `PUBLIC, anon, authenticated` on `customers`, `customer_addresses`, `orders`, `order_items` -> run privilege verification SQL & full integration tests.
- [ ] **Phase 3 (`SEC-03` + `SEC-04`):** Add `caffeine` to `pom.xml` -> refactor `RateLimitFilter` to bounded per-bucket Caffeine caches -> add checkout & COD conversion rate limiting (IP + user + phone + `Retry-After`) -> run `RateLimitFilterTest` & `OrderThrottleIntegrationTest`.
- [ ] **Phase 4 (`BRAND-01`):** Wire `ProductDetailSpecification` DTOs -> remove hardcoded workshop/Sapphire copy in `ProductDetailClient.tsx` -> cleanse confirmed seed/mock descriptions -> update & run Vitest suite.
- [ ] **Phase 5:** Execute full `mvn clean test -B`, `npm run type-check`, `npm run lint`, `npm test`, and PostgREST/Flyway verification on staging before production deployment.
