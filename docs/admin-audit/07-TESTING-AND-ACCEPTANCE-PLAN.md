# VARELLION — Testing & Acceptance Master Plan
## Multi-Tier Quality Assurance, Test Scenarios & Definition of Done

> **Auditor Role:** Quality Engineering Lead & Automated Testing Specialist  
> **Frameworks:** Vitest (Frontend), JUnit 5 + MockMvc (Backend), Playwright (E2E)  
> **Status:** SPECIFIED WITH ACCEPTANCE CRITERIA

---

## 1. Testing Pyramid Strategy

```
          /\
         /  \     E2E Admin Workflows (Playwright)
        /----\
       /      \   Contract & Integration Tests (MockMvc & Vitest)
      /--------\
     /          \ Unit Tests (Components, State Machines, Services)
    /------------\
```

---

## 2. The 17 Critical Test Scenarios (Explicit Verification Matrix)

| # | Scenario | Component / Layer | Input & Setup | Expected Result / Assertion |
| :- | :--- | :--- | :--- | :--- |
| **01** | Non-admin tries accessing `/admin/**` | Frontend (`AdminGuard`) | User with `role: USER` navigates to `/admin/orders` | Redirects to `/login` or displays `403 Forbidden` view; NO admin UI or data rendered |
| **02** | Non-admin calls admin API directly | Backend (`SecurityConfig`) | User token with `ROLE_USER` sends `GET /api/admin/orders` | HTTP 403 Forbidden with `{ "status": 403, "error": "Forbidden" }` |
| **03** | Admin accesses authorized page | Full Stack | User token with `ROLE_ADMIN` opens `/admin/dashboard` | HTTP 200 OK; layout renders with navigation and live KPIs |
| **04** | Expired admin session | Frontend (`api.ts`) | Stored token is expired, cookie refresh fails | Automatically clears user state and redirects to `/login?redirect=/admin` |
| **05** | Invalid product submission | Backend & Frontend | `POST /api/admin/products` with negative price or blank name | HTTP 400 Bad Request with field validation errors in Arabic |
| **06** | Duplicate product SKU | Database & Backend | Create product with SKU matching existing active product | HTTP 409 Conflict with error "رمز SKU مسجل مسبقاً" |
| **07** | Insufficient stock checkout | Backend (`OrderService`) | Customer attempts checkout with quantity > Available-to-Sell | Throws `BusinessException("الكمية المطلوبة غير متوفرة في المخزون")` |
| **08** | Concurrent stock updates | Database & Backend | 2 concurrent requests updating stock on same UUID | Pessimistic write lock serializes execution; zero deadlocks, stock balances accurately |
| **09** | Invalid order status transition | Backend State Machine | Attempt transition `DELIVERED` ➔ `CONFIRMED` or `CANCELLED` ➔ `SHIPPED` | HTTP 400/422 with message "لا يمكن تحويل حالة الطلب..." |
| **10** | Duplicate order status request | Backend Idempotency | Send identical status transition twice in parallel | Second request returns current order state immediately without duplicate history entry |
| **11** | Cancelled order financial math | Database & Analytics | Cancel order with amount EGP 2,500 | Order excluded from net revenue; stock reservation released |
| **12** | Customer with zero orders | Frontend & Backend | View customer profile who registered but placed no orders | `totalSpent = 0.00`, `totalOrders = 0`, orders table displays clean empty state |
| **13** | Dashboard with zero data | Frontend Dashboard | Database with zero orders or products | Displays `0 EGP`, `0 Orders`, empty chart message without JavaScript crash |
| **14** | Analytics date boundaries | Backend Analytics | Request `days=7` when month changes (e.g. Oct 31 to Nov 1) | Date range calculated in UTC/local timezone without off-by-one day bugs |
| **15** | Backend unavailable / down | Frontend (`api.ts`) | Network failure or backend restart | Clean non-blocking toast "تعذر الاتصال بالسيرفر، يرجى المحاولة لاحقاً" |
| **16** | Invalid image URL injection | Frontend & Backend | Image URL containing `javascript:` or malformed link | Input validation regex rejects payload with "رابط الصورة غير صالح" |
| **17** | Admin action audit logging | Database Audit Trail | Admin transitions order status | Row created in `public.order_status_history` containing `actor_id` of admin |

---

## 3. Definition of Done (DoD) per Task

Every implementation task must satisfy the following checklist before being marked complete:
1. **Type Safety:** `npm run type-check` passes with zero TypeScript errors.
2. **Build Success:** `npm run build` (Frontend) and `mvn test-compile` (Backend) succeed without warnings.
3. **Automated Tests:** Unit and integration tests for the task pass.
4. **API Match:** Request and response match the exact DTOs in `03-API-CONTRACT-MASTER.md`.
5. **No Regressions:** Storefront customer-facing browsing, cart, and checkout remain 100% operational.
6. **User Acceptance:** Visual verification by the business owner.
