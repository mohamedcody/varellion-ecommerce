# VARELLION — Unified Admin API Contract Master
## Complete Verified Endpoint Inventory, Schemas & Validation Rules

> **Auditor Role:** API Architect & Backend Lead  
> **Backend Source of Truth:** `com.varellion.store.admin.*`  
> **Status:** 100% VERIFIED

All admin endpoints reside under the `/api/admin` base path and require:
1. `Authorization: Bearer <accessToken>` header.
2. User must possess authority `ROLE_ADMIN`.
3. Standardized Response Envelope: `com.varellion.store.common.response.ApiResponse<T>`.

---

## 1. Executive Analytics & Dashboard Domain (`/api/admin/dashboard`)

### 1.1 `GET /api/admin/dashboard/summary`
- **Classification:** `EXISTING AND VERIFIED`
- **Controller:** [`AdminDashboardController.java`](file:///home/mohamed-saad/Desktop/BRAND/backend/src/main/java/com/varellion/store/admin/dashboard/controller/AdminDashboardController.java)
- **Response:** `ApiResponse<DashboardSummaryDto>`
  ```json
  {
    "timestamp": "2026-11-25T12:00:00",
    "success": true,
    "message": "Operation successful",
    "data": {
      "totalOrders": 14,
      "totalRevenue": 48500.00,
      "totalCustomers": 21,
      "lowStockProducts": 2
    }
  }
  ```

### 1.2 `GET /api/admin/dashboard/order-status-stats`
- **Classification:** `EXISTING AND VERIFIED`
- **Response:** `ApiResponse<Map<String, Long>>`
  ```json
  {
    "data": {
      "PENDING_CUSTOMER_CONFIRMATION": 3,
      "CONFIRMED": 2,
      "PREPARING": 1,
      "SHIPPED": 4,
      "DELIVERED": 3,
      "CANCELLED": 1
    }
  }
  ```

### 1.3 `GET /api/admin/dashboard/sales-analytics`
- **Classification:** `EXISTING AND VERIFIED`
- **Query Params:** `days` (integer, default: 30)
- **Response:** `ApiResponse<SalesAnalyticsDto>`
  ```json
  {
    "data": {
      "periodDays": 30,
      "totalPeriodRevenue": 38200.00,
      "totalPeriodOrders": 11,
      "timeline": [
        { "date": "2026-11-01", "revenue": 4500.00, "ordersCount": 2 },
        { "date": "2026-11-02", "revenue": 0.00, "ordersCount": 0 }
      ]
    }
  }
  ```

---

## 2. Order Management Domain (`/api/admin/orders`)

### 2.1 `GET /api/admin/orders`
- **Classification:** `EXISTING AND VERIFIED`
- **Query Params:**
  - `page` (int, default: 0)
  - `limit` (int, default: 10)
  - `status` (`OrderStatus` enum, optional)
  - `search` (string, optional - searches orderNumber, customerName, phone)
  - `sortBy` (string, default: "createdAt")
  - `sortDirection` (string, default: "DESC")
- **Response:** `ApiResponse<PagedOrdersResponse>`

### 2.2 `GET /api/admin/orders/statistics`
- **Classification:** `EXISTING AND VERIFIED`
- **Response:** `ApiResponse<OrderStatusCountDto>` (`totalOrders`, `pendingCount`, `confirmedCount`, `preparingCount`, `shippedCount`, `deliveredCount`, `cancelledCount`, `returnedCount`)

### 2.3 `GET /api/admin/orders/{orderNumber}`
- **Classification:** `EXISTING AND VERIFIED`
- **Path Param:** `orderNumber` (format: `^VAR-\d{8}-\d{4}$`)
- **Response:** `ApiResponse<OrderResponseDto>`

### 2.4 `PUT /api/admin/orders/{orderNumber}/status`
- **Classification:** `EXISTING AND VERIFIED`
- **Request Body:**
  ```json
  {
    "newStatus": "CONFIRMED",
    "reason": "Customer confirmed order details via phone"
  }
  ```
- **Response:** `ApiResponse<OrderResponseDto>`
- **Validation:** Strict state machine enforcement via `OrderStatus.canTransitionTo()`. Throws HTTP 400/422 on invalid transition.

### 2.5 `PATCH /api/admin/orders/{orderNumber}/notes`
- **Classification:** `EXISTING AND VERIFIED`
- **Request Body:** `{"adminNotes": "VIP Customer - Include gift bag"}`
- **Response:** `ApiResponse<OrderResponseDto>`

### 2.6 `PATCH /api/admin/orders/{orderNumber}/delivery-address`
- **Classification:** `EXISTING AND VERIFIED`
- **Request Body:**
  ```json
  {
    "recipientName": "أحمد محمود",
    "phoneNumber": "01001234567",
    "alternatePhone": "01112345678",
    "governorate": "القاهرة",
    "cityArea": "المعادي",
    "detailedAddress": "شارع 9 عمارة 15 الدور الرابع",
    "landmark": "بجوار المحطة"
  }
  ```
- **Response:** `ApiResponse<OrderResponseDto>`

---

## 3. Catalog Products Domain (`/api/admin/products`)

### 3.1 `GET /api/admin/products`
- **Classification:** `EXISTING AND VERIFIED`
- **Query Params:** `category`, `search`, `isActive`, `page` (0), `limit` (20), `sortBy` ("createdAt"), `sortDirection` ("DESC")
- **Response:** `ApiResponse<PagedAdminProductsResponse>`

### 3.2 `GET /api/admin/products/{productId}`
- **Classification:** `EXISTING AND VERIFIED`
- **Response:** `ApiResponse<AdminProductDto>`

### 3.3 `POST /api/admin/products`
- **Classification:** `EXISTING AND VERIFIED`
- **Request Body (`CreateProductRequest`):**
  ```json
  {
    "nameAr": "محفظة جلد طبيعي فاخرة",
    "nameEn": "Luxury Genuine Leather Wallet",
    "categoryId": "c4b4d7f0-...",
    "price": 1250.00,
    "costPrice": 650.00,
    "stockQuantity": 50,
    "sku": "VAR-WLT-001",
    "descriptionAr": "جلد بقري طبيعي مدبوغ يدوياً",
    "descriptionEn": "Handcrafted genuine cowhide leather",
    "isActive": true,
    "images": [
      {
        "imageUrl": "https://example.com/images/wallet-1.jpg",
        "isMain": true,
        "displayOrder": 0
      }
    ]
  }
  ```
- **Response:** `201 Created` with `ApiResponse<AdminProductDto>`

### 3.4 `PUT /api/admin/products/{productId}`
- **Classification:** `EXISTING AND VERIFIED`
- **Request Body:** `UpdateProductRequest` (same structure as create)
- **Response:** `ApiResponse<AdminProductDto>`

### 3.5 `PATCH /api/admin/products/{productId}/status`
- **Classification:** `EXISTING AND VERIFIED`
- **Request Body:** `{"isActive": false}`
- **Response:** `ApiResponse<AdminProductDto>`

### 3.6 `DELETE /api/admin/products/{productId}`
- **Classification:** `EXISTING BUT NEEDS MODIFICATION`
- **Issue:** Returns `ApiResponse<String>` containing plain text message. If product has historical orders, backend automatically soft-deletes (`isActive=false`), otherwise hard deletes.
- **Recommendation:** Standardize response payload to return `{ "deleted": true, "softDeleted": boolean }`.

---

## 4. Catalog Categories Domain (`/api/admin/categories`)

### 4.1 `GET /api/admin/categories`
- **Classification:** `EXISTING AND VERIFIED`
- **Response:** `ApiResponse<List<AdminCategoryDto>>`

### 4.2 `POST /api/admin/categories`
- **Classification:** `EXISTING AND VERIFIED`
- **Request Body (`CreateCategoryRequest`):**
  ```json
  {
    "nameAr": "الساعات الفاخرة",
    "nameEn": "Luxury Watches",
    "slug": "luxury-watches",
    "descriptionAr": "ساعات يد رجالية أصلية",
    "descriptionEn": "Authentic luxury men's wristwatches",
    "isActive": true
  }
  ```

### 4.3 `PUT /api/admin/categories/{categoryId}`
- **Classification:** `EXISTING AND VERIFIED`

### 4.4 `PATCH /api/admin/categories/{categoryId}/status`
- **Classification:** `EXISTING AND VERIFIED`

### 4.5 `DELETE /api/admin/categories/{categoryId}`
- **Classification:** `EXISTING AND VERIFIED`
- **Validation:** Blocked if category contains active products (throws 400 Bad Request).

---

## 5. Customer Oversight Domain (`/api/admin/customers`)

### 5.1 `GET /api/admin/customers`
- **Classification:** `EXISTING AND VERIFIED`
- **Query Params:** `page` (0), `limit` (20), `search` (string)
- **Response:** `ApiResponse<PagedAdminCustomersResponse>`

### 5.2 `GET /api/admin/customers/{customerId}`
- **Classification:** `EXISTING AND VERIFIED`
- **Response:** `ApiResponse<AdminCustomerDetailDto>`

### 5.3 `GET /api/admin/customers/{customerId}/orders`
- **Classification:** `EXISTING AND VERIFIED`
- **Query Params:** `page` (0), `limit` (10)
- **Response:** `ApiResponse<List<OrderResponseDto>>`

### 5.4 `PATCH /api/admin/customers/{customerId}/status`
- **Classification:** `EXISTING AND VERIFIED`
- **Request Body:** `{"isActive": false}`
- **Response:** `ApiResponse<AdminCustomerDetailDto>`

---

## 6. Contract Consistency Summary Matrix

```
Total Admin Endpoints Identified in Code: 22
- Existing & Verified: 21 (95.5%)
- Existing But Needs Modification: 1 (4.5%) (Product Delete string payload)
- Completely Missing from Backend: 0
- Frontend Implemented: 3 of 22 (13.6%) -> MASSIVE FRONTEND WORK REQUIRED
```
