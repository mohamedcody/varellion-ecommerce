# FSM-01: Statutory 14-Day Return & Exchange Transition Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enable legal transitions from `DELIVERED` to `RETURNED` and `EXCHANGED` across the Backend Order State Machine and Frontend Admin & Customer Tracking interfaces (`FSM-01`) so the store complies with Egyptian Consumer Protection Law No. 181/2018 (14-day return/exchange right).

**Architecture:** Update `OrderStatus.canTransitionTo(OrderStatus)` in the backend to allow `DELIVERED -> RETURNED | EXCHANGED` while preserving strict terminal guards for `CANCELLED`, `EXPIRED`, `RETURNED`, and `EXCHANGED`, and preserving existing post-shipment inventory safety (no silent stock auto-increment without physical inspection). Mirror the exact transition graph in frontend `PERMITTED_STATUS_TRANSITIONS` (`adminOrders.ts`) and ensure `OrderTrackingTimeline.tsx` renders accurate post-delivery `RETURNED` and `EXCHANGED` states instead of misclassifying them as failed delivery or pending confirmation.

**Tech Stack:** Java 17, Spring Boot 3.3.4, JUnit 5, Mockito (Backend); Next.js 15, React 19, TypeScript, Vitest, React Testing Library (Frontend).

**Spec:** `VARELLION_AUDIT_REPORT.md` (Finding FSM-01: Statutory 14-Day Return Hard-Block in Order Status Machine)

---

## Global Constraints
- `OrderStatus.DELIVERED` MUST permit transitions ONLY to `RETURNED` and `EXCHANGED` (all other targets including `CANCELLED`, `SHIPPED`, `PREPARING`, `CONFIRMED`, `PENDING_CUSTOMER_CONFIRMATION`, `DELIVERY_FAILED`, `EXPIRED`, `DELIVERED` MUST return `false`).
- `OrderStatus.CANCELLED`, `OrderStatus.EXPIRED`, `OrderStatus.RETURNED`, and `OrderStatus.EXCHANGED` MUST remain strictly terminal (`canTransitionTo` returns `false` for every target).
- Transitioning from `DELIVERED` to `RETURNED` or `EXCHANGED` MUST record an `OrderStatusHistory` audit entry (`previousStatus = "DELIVERED"`, `newStatus`, `reason`, `actorId`) and MUST NOT mutate `stockQuantity` or `reservedQuantity` (handled separately in `INV-01` warehouse receiving flow).
- `public.orders.order_status` database `CHECK` constraint (`V5__create_orders_module.sql:51-63`) already permits `'RETURNED'` and `'EXCHANGED'` — no schema migration is required.
- Maintain all existing passing tests across Backend (`mvn test`) and Frontend (`npm test` + `npm run type-check`).

## Review Focus
1. `DELIVERED` -> `CANCELLED` or backward to `SHIPPED`/`CONFIRMED`/`PREPARING`: MUST throw `BusinessException` and never call `orderRepository.save(...)`.
2. `DELIVERED` -> `RETURNED` or `EXCHANGED`: MUST succeed, persist `OrderStatusHistory`, and never call `productRepository.save(...)` (no unverified automatic stock increment or double deduction).
3. Terminal states (`RETURNED`, `EXPIRED`, `CANCELLED`, `EXCHANGED`) transitioning to any other status: MUST return `false` / throw `BusinessException`.
4. Admin modal (`OrderStatusUpdateDialog`) opened on a `DELIVERED` order: MUST render status dropdown containing ONLY `RETURNED` and `EXCHANGED`, NOT the "حالة نهائية" dead-end message.
5. Customer tracking timeline (`OrderTrackingTimeline`) for `RETURNED` and `EXCHANGED`: MUST display dedicated return/exchange notices instead of the misleading "تعذر تسليم الشحنة" (`DELIVERY_FAILED`) banner or step-0 pending highlight.

---

## Tasks

### Task 1: Backend Order State Machine & Service Tests (`FSM-01`)

**Files:**
- Modify: `backend/src/main/java/com/varellion/store/order/entity/OrderStatus.java:18-52`
- Create: `backend/src/test/java/com/varellion/store/order/entity/OrderStatusTest.java`
- Modify: `backend/src/test/java/com/varellion/store/order/service/OrderServiceTest.java:453-471`

**Interfaces:**
- Consumes: `OrderStatus` enum values (`PENDING_CUSTOMER_CONFIRMATION`, `CONFIRMED`, `PREPARING`, `SHIPPED`, `DELIVERED`, `DELIVERY_FAILED`, `CANCELLED`, `EXPIRED`, `RETURNED`, `EXCHANGED`), `OrderService.updateOrderStatus(String orderNumber, OrderStatus newStatus, String reason, Long actorId)`
- Produces:
  - `OrderStatus.canTransitionTo(OrderStatus nextStatus)`: returns `true` for `DELIVERED -> RETURNED | EXCHANGED` and `false` for all other targets from `DELIVERED` or from terminal states (`CANCELLED`, `EXPIRED`, `RETURNED`, `EXCHANGED`).

- [ ] **Step 1: Write failing tests (RED)**
  - Create `backend/src/test/java/com/varellion/store/order/entity/OrderStatusTest.java`:
    - `delivered_PermitsReturnAndExchangeOnly`: assert `DELIVERED.canTransitionTo(RETURNED)` is `true`, `DELIVERED.canTransitionTo(EXCHANGED)` is `true`, and `DELIVERED.canTransitionTo(target)` is `false` for `CANCELLED`, `EXPIRED`, `SHIPPED`, `PREPARING`, `CONFIRMED`, `PENDING_CUSTOMER_CONFIRMATION`, `DELIVERY_FAILED`, `DELIVERED`, and `null`.
    - `terminalStates_RejectAllTransitions`: parameterize or loop over `{CANCELLED, EXPIRED, RETURNED, EXCHANGED}` and assert `canTransitionTo(target)` is `false` for every `OrderStatus` value.
  - In `backend/src/test/java/com/varellion/store/order/service/OrderServiceTest.java`:
    - Keep `updateOrderStatus_ThrowsBusinessException_WhenTerminalState` (which tests `DELIVERED -> CANCELLED` throws `BusinessException` and never saves) and rename/clarify its `@DisplayName` to `"updateOrderStatus: Throws BusinessException (400) when transitioning from DELIVERED to CANCELLED"`.
    - Add `updateOrderStatus_AllowsReturnFromDelivered_RecordsHistoryWithoutMutatingStock`: set `sampleOrder.setOrderStatus(OrderStatus.DELIVERED)` with an `OrderItem`, call `orderService.updateOrderStatus("VAR-20261028-0001", OrderStatus.RETURNED, "14-day customer return", 100L)`, assert `dto.getOrderStatus() == OrderStatus.RETURNED`, `statusHistory` contains `previousStatus = "DELIVERED"` and `newStatus = "RETURNED"`, and `verify(productRepository, never()).save(any())`.
    - Add `updateOrderStatus_AllowsExchangeFromDelivered_RecordsHistoryWithoutMutatingStock`: same assertions for `OrderStatus.EXCHANGED`.
    - Add `updateOrderStatus_ThrowsBusinessException_WhenTransitioningFromReturned`: set `sampleOrder.setOrderStatus(OrderStatus.RETURNED)`, assert transitioning to `DELIVERED` or `EXCHANGED` throws `BusinessException`.
  - Run: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test -Dtest=OrderStatusTest,OrderServiceTest`
  - Expected: FAIL (`DELIVERED.canTransitionTo(RETURNED)` returns `false`, `BusinessException` thrown in `OrderServiceTest`).

- [ ] **Step 2: Update `OrderStatus.canTransitionTo` in `OrderStatus.java` (GREEN)**
  - Update the Javadoc on `canTransitionTo` (`OrderStatus.java:18-25`) to list terminal states accurately as `(CANCELLED, EXPIRED, RETURNED, EXCHANGED)` and note that `DELIVERED` permits statutory post-delivery `RETURNED` and `EXCHANGED` transitions.
  - Split `case DELIVERED -> nextStatus == RETURNED || nextStatus == EXCHANGED;` out of the terminal `case CANCELLED, EXPIRED, RETURNED, EXCHANGED -> false;` branch (`OrderStatus.java:49-50`).
  - Run: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test -Dtest=OrderStatusTest,OrderServiceTest`
  - Expected: PASS (all tests in `OrderStatusTest` and `OrderServiceTest` pass).

- [ ] **Step 3: Commit backend state machine changes**
  - Run:
    ```bash
    git add backend/src/main/java/com/varellion/store/order/entity/OrderStatus.java backend/src/test/java/com/varellion/store/order/entity/OrderStatusTest.java backend/src/test/java/com/varellion/store/order/service/OrderServiceTest.java
    git commit -m "feat(orders): permit DELIVERED -> RETURNED/EXCHANGED transitions for 14-day returns (FSM-01)"
    ```

---

### Task 2: Frontend Admin Status Transitions & Customer Tracking Display (`FSM-01`)

**Files:**
- Modify: `frontend/src/services/adminOrders.ts:25-37`
- Modify: `frontend/src/components/orders/OrderTrackingTimeline.tsx:55-157`
- Modify: `frontend/src/components/orders/OrderTrackingCard.tsx:58-76`
- Modify: `frontend/src/components/admin/__tests__/OrderStatusUpdateDialog.test.tsx:62-80`
- Modify: `frontend/src/components/orders/__tests__/OrderTrackingTimeline.test.tsx`

**Interfaces:**
- Consumes: `OrderStatus` union type (`frontend/src/types/index.ts:172-182`), `ORDER_STATUS_META`, `getPermittedNextStatuses` (`frontend/src/services/adminOrders.ts`)
- Produces:
  - `PERMITTED_STATUS_TRANSITIONS.DELIVERED = ['RETURNED', 'EXCHANGED']`
  - `OrderStatusUpdateDialog`: offers `RETURNED` and `EXCHANGED` options for `DELIVERED` orders while still displaying `"هذا الطلب في حالة نهائية"` for `CANCELLED`, `EXPIRED`, `RETURNED`, and `EXCHANGED`.
  - `OrderTrackingTimeline`: separates `isReturned = status === 'RETURNED'`, `isExchanged = status === 'EXCHANGED'`, and `isFailed = status === 'DELIVERY_FAILED'` with accurate Arabic status banners and `getActiveStepIndex` returning `3` for `RETURNED` / `EXCHANGED` (since the order passed delivery).

- [ ] **Step 1: Write failing frontend tests (RED)**
  - In `frontend/src/components/admin/__tests__/OrderStatusUpdateDialog.test.tsx`:
    - Replace `renders terminal state message when order is DELIVERED` with `allows RETURNED and EXCHANGED transitions when order is DELIVERED`: render with `orderStatus: 'DELIVERED'`, assert `<select>` labeled `/الحالة الجديدة/i` exists with options containing `'RETURNED'` and `'EXCHANGED'` (and NOT `'CANCELLED'` or `'SHIPPED'`), and submit `'RETURNED'` to verify `adminOrdersService.updateOrderStatus` is called with `{ orderNumber: 'VAR-20261028-0001', newStatus: 'RETURNED', ... }`.
    - Add `renders terminal state message when order is RETURNED or EXCHANGED`: assert `/هذا الطلب في حالة نهائية/i` is shown and no `<select>` is rendered when `orderStatus` is `'RETURNED'` or `'EXCHANGED'`.
  - In `frontend/src/components/orders/__tests__/OrderTrackingTimeline.test.tsx`:
    - Add test verifying `status="RETURNED"` displays a return confirmation alert (`تم استرجاع الطلب`) and does NOT display `"تعذر تسليم الشحنة"`.
    - Add test verifying `status="EXCHANGED"` displays an exchange confirmation alert (`تم استبدال الطلب`) and does NOT highlight step 0 (`timeline-step-received`) as current pending step.
  - Run: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npx vitest run src/components/admin/__tests__/OrderStatusUpdateDialog.test.tsx src/components/orders/__tests__/OrderTrackingTimeline.test.tsx`
  - Expected: FAIL (`DELIVERED` renders terminal message; `RETURNED` renders `"تعذر تسليم الشحنة"`).

- [ ] **Step 2: Update `adminOrders.ts`, `OrderTrackingTimeline.tsx`, and `OrderTrackingCard.tsx` (GREEN)**
  - In `frontend/src/services/adminOrders.ts:32`: update `DELIVERED: []` to `DELIVERED: ['RETURNED', 'EXCHANGED']`.
  - In `frontend/src/components/orders/OrderTrackingTimeline.tsx`:
    - Update `getActiveStepIndex`: map `'RETURNED'` and `'EXCHANGED'` alongside `'DELIVERED'` -> `3`.
    - Separate `const isFailed = status === 'DELIVERY_FAILED';`, `const isReturned = status === 'RETURNED';`, `const isExchanged = status === 'EXCHANGED';`.
    - Update `isCompleted` / `isCurrent` guards so `isCancelled || isReturned || isExchanged` does not falsely show an active in-progress step, and render distinct Arabic `role="alert"` banners for `isReturned` (`تم استرجاع الطلب بنجاح وفق سياسة الضمان والاسترجاع.`) and `isExchanged` (`تم استبدال الطلب بنجاح وفق سياسة الضمان والاستبدال.`).
  - In `frontend/src/components/orders/OrderTrackingCard.tsx:62-75`: add styled badge cases for `RETURNED` and `EXCHANGED` so fallback badge styling/text matches `ORDER_STATUS_META`.
  - Run: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npx vitest run src/components/admin/__tests__/OrderStatusUpdateDialog.test.tsx src/components/orders/__tests__/OrderTrackingTimeline.test.tsx`
  - Expected: PASS.

- [ ] **Step 3: Full Verification & Commit**
  - Run backend test suite: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test`
  - Run frontend type-check and test suite: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npm run type-check && npm test`
  - Expected: 100% pass with 0 failures or skipped tests.
  - Commit:
    ```bash
    git add frontend/src/services/adminOrders.ts frontend/src/components/orders/OrderTrackingTimeline.tsx frontend/src/components/orders/OrderTrackingCard.tsx frontend/src/components/admin/__tests__/OrderStatusUpdateDialog.test.tsx frontend/src/components/orders/__tests__/OrderTrackingTimeline.test.tsx
    git commit -m "feat(admin,tracking): support DELIVERED -> RETURNED/EXCHANGED workflow in UI (FSM-01)"
    ```
