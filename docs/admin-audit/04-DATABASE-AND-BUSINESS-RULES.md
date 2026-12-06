# VARELLION — Database & Business Rules Master Specification
## State Machines, Inventory Invariants & Financial Definitions

> **Auditor Role:** Enterprise Data Architect & Business Rules Engineer  
> **Source of Truth:** PostgreSQL Schemas `V1`–`V13`, `OrderStatus.java`, `OrderService.java`  
> **Status:** COMPREHENSIVELY DEFINED & VERIFIED

---

## 1. The 10-State Order Lifecycle Machine

The VARELLION order system operates on a deterministic, non-reversible Finite State Machine implemented in [`OrderStatus.java`](file:///home/mohamed-saad/Desktop/BRAND/backend/src/main/java/com/varellion/store/order/entity/OrderStatus.java) and enforced by database check constraints on `public.orders`.

```
[ PENDING_CUSTOMER_CONFIRMATION ] 
       │              │
       ├──────────────┼──────────────┐
       ▼              ▼              ▼
  [ CONFIRMED ]  [ CANCELLED ]  [ EXPIRED ]
       │              ▲
       ├──────────────┤
       ▼              │
  [ PREPARING ] ──────┘
       │              ▲
       ▼              │
   [ SHIPPED ] ───────┤
       │   │          │
       │   ▼          │
       │ [ DELIVERY_FAILED ]
       │      │       │
       ▼      ▼       │
   [ DELIVERED ]      │
       │              ▼
       └────────► [ RETURNED / EXCHANGED ]
```

### 1.1 Permitted Transitions Table

| Current Status | Permitted Next Statuses | Action Trigger | Inventory Effect |
| :--- | :--- | :--- | :--- |
| **`PENDING_CUSTOMER_CONFIRMATION`** | `CONFIRMED`, `CANCELLED`, `EXPIRED` | Phone verification / timeout | Releases reservation on cancel/expire |
| **`CONFIRMED`** | `PREPARING`, `SHIPPED`, `CANCELLED` | Packaging start or instant dispatch | Releases reservation on cancel |
| **`PREPARING`** | `SHIPPED`, `CANCELLED` | Handover to courier / customer cancel | Releases reservation on cancel |
| **`SHIPPED`** | `DELIVERED`, `DELIVERY_FAILED`, `RETURNED`, `CANCELLED` | Courier delivery update / refusal | Deducts physical stock & reservation |
| **`DELIVERY_FAILED`** | `SHIPPED`, `DELIVERED`, `RETURNED`, `CANCELLED` | Courier re-attempt or final return | No automatic stock re-addition |
| **`DELIVERED`** | *(Terminal — None)* | Final customer acceptance | Revenue locked |
| **`CANCELLED`** | *(Terminal — None)* | Cancellation recorded | Stock reservation released |
| **`EXPIRED`** | *(Terminal — None)* | 24h cron expiration | Stock reservation released |
| **`RETURNED`** | *(Terminal — None)* | Warehouse receipt & refund | Physical inspection required |
| **`EXCHANGED`** | *(Terminal — None)* | Replacement order created | Handled via linked order |

---

## 2. Inventory Invariants & Concurrency Rules

### 2.1 The Two-Tier Inventory Model
Every product in `public.products` maintains two separate integer columns:
- `stock_quantity`: Physical units located in the warehouse.
- `reserved_quantity`: Units committed to active, pre-shipment orders.
- **Available to Sell (ATS):** `ATS = stock_quantity - reserved_quantity`.

### 2.2 Concurrency & Deadlock Prevention Policy (SEC-INV-01)
When modifying an order's status or stock balance:
1. All affected products MUST be locked using **Pessimistic Write Locks** (`SELECT ... FOR UPDATE` via `productRepository.findByIdForUpdate()`).
2. Locks MUST always be acquired in **natural ascending sort order of UUIDs** (`TreeMap<UUID, Integer>`). This mathematically guarantees zero database deadlocks even under heavy concurrent admin actions.
3. **Bound Safety:** `Math.max(0, current - deduction)` is strictly enforced on all integer adjustments to prevent negative inventory bugs.

---

## 3. Financial & Analytics Accounting Definitions

To avoid executive reporting inaccuracies, financial metrics are formally categorized:

| Metric | Business Definition | Order Statuses Included | Formula |
| :--- | :--- | :--- | :--- |
| **Net Realized Revenue** | Actual recognized, collected revenue from completed sales | `DELIVERED` | $\sum \text{totalAmount}$ of `DELIVERED` |
| **Committed Pipeline** | Orders confirmed and currently being fulfilled or in courier transit | `CONFIRMED`, `PREPARING`, `SHIPPED` | $\sum \text{totalAmount}$ of pipeline orders |
| **Gross Order Volume (GMV)** | Total commercial volume of all orders placed | All except `CANCELLED` and `EXPIRED` | Backend's current `calculateTotalRevenue()` |
| **Unrealized Pending** | Orders created by visitors awaiting customer confirmation | `PENDING_CUSTOMER_CONFIRMATION` | $\sum \text{totalAmount}$ of pending |
| **Lost / Cancelled Volume** | Lost revenue from abandoned or cancelled orders | `CANCELLED`, `EXPIRED` | $\sum \text{totalAmount}$ of cancelled |

### 3.3 Customer Lifetime Value (CLV / Total Spent)
- **Current Backend Implementation:** Sums all orders where status is not `CANCELLED` or `EXPIRED`.
- **Architectural Recommendation:** Provide two values in the UI:
  1. *Total Purchased (Delivered):* Actual money collected.
  2. *Total Orders Count:* Full engagement count.

---

## 4. Administrative Security Constraints

### 4.1 Maximum 5 Admins Invariant
- **Rule:** The system must strictly prohibit more than 5 users holding `role = 'ADMIN'`.
- **Enforcement:** Enforced at the database layer via PostgreSQL trigger `trg_limit_max_admins` with transactional advisory lock (`pg_advisory_xact_lock`), preventing race conditions.
