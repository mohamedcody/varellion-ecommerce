# VARELLION — Open Questions & Strategic Architectural Decisions
## Decisions Requiring Business Owner Confirmation Prior to Implementation

> **Auditor Role:** Chief Technology Officer & Principal Technical Advisor  
> **Status:** PENDING BUSINESS STAKEHOLDER DECISION

---

## 1. Open Strategic Decisions

### Decision 1: Product Media Strategy (Direct URL vs. File Upload)
- **Context:** The Spring Boot backend `CreateProductRequest` expects image URLs (`List<ProductImageInputDto>`). There is currently no backend endpoint for multipart binary file uploads.
- **Options:**
  - **Option A (Recommended for Phase 2):** Use validated image URL inputs (linking to Unsplash, Cloudinary, or Supabase CDN URLs). Fast, lightweight, zero backend changes.
  - **Option B (Enhanced):** Implement direct client-side upload to a public Supabase Storage bucket (`products/`), then pass the resulting public CDN URL to the Spring Boot API.
- **Recommendation:** Proceed with Option A for Phase 2, and add Option B as a non-breaking UX enhancement.

### Decision 2: Executive Revenue Definition on Dashboard
- **Context:** The backend's `calculateTotalRevenue()` currently sums all orders that are not `CANCELLED` or `EXPIRED`. This means orders that are still pending phone confirmation are counted in "Total Revenue".
- **Options:**
  - **Option A:** Keep current formula (representing Gross Merchandise Value / Pipeline Volume).
  - **Option B (Recommended):** Display two distinct metrics: **"صافي الإيرادات المحصلة (Net Delivered Revenue)"** and **"إجمالي الطلبات تحت التنفيذ (Active Pipeline)"**.
- **Recommendation:** Option B prevents misleading executive figures while maintaining transparency.

### Decision 3: Product Catalog Structure (Flat SKU vs. Variants)
- **Context:** Preliminary plans mentioned product variants (e.g. Size/Color). The database schema `public.products` is strictly designed around flat products with SKU, price, and stock.
- **Decision:** Confirm that VARELLION's current catalog (luxury watches, cardholders, leather wallets) does NOT require a multi-variant matrix at this stage. Each distinct SKU is managed as an independent product.

### Decision 4: Enforcement of Maximum 5 Admins
- **Context:** The business owner requested a security limit of $\le 5$ administrators.
- **Decision:** Activate the audited PostgreSQL trigger `trg_limit_max_admins` on `public.users` in Supabase to provide hardware-level transactional enforcement against account compromise.

---

## 2. Confirmation of Strict Non-Destructive Invariants

By approving this blueprint, the following non-negotiable safety rules are permanently locked:
1. **Zero Data Destruction:** Historical orders and financial records can NEVER be hard deleted by any user or administrator.
2. **Backend Authority:** Frontend calculations are strictly for presentation; the Spring Boot backend is the sole authority for stock availability, order totals, and status transitions.
3. **No Breaking Customer Changes:** All customer-facing storefront features (browsing, cart, checkout) remain 100% untouched.
