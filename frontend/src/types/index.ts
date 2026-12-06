/**
 * VARELLION TypeScript Domain Model & Data Contracts
 * Matched 1:1 with PostgreSQL Schema & Spring Boot 3.3.4 Backend DTOs
 */

// ============================================================================
// 1. Generic Backend Response Envelopes
// ============================================================================

export interface ApiResponse<T> {
  timestamp: string;
  success: boolean;
  message: string;
  data: T;
}

export interface ErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  validationErrors?: Record<string, string>;
}

// ============================================================================
// 1.1 Security & Authentication (public.users, Spring Boot Auth DTOs)
// ============================================================================

export interface LoginRequest {
  identifier: string; // email or username
  password: string;
}

export interface RegisterRequest {
  username: string;
  email: string;
  password: string;
}

export interface GoogleLoginRequest {
  idToken: string;
}

export interface AuthResponse {
  accessToken: string;
  email: string;
  username: string;
  role: string; // "USER" | "ADMIN"
  message: string;
}

export interface AuthUser {
  email: string;
  username: string;
  role: string;
}

// ============================================================================
// 2. Catalog & Products (public.categories, public.products, public.product_images)
// ============================================================================

export interface Category {
  categoryId: string;
  nameAr: string;
  nameEn: string;
  slug: string;
  descriptionAr?: string;
  descriptionEn?: string;
  isActive: boolean;
  productCount?: number;
}

export interface ProductImage {
  imageId: string;
  productId?: string;
  imageUrl: string;
  isMain: boolean;
  displayOrder: number;
  altAr?: string;
  altEn?: string;
}

export interface ProductSpecification {
  labelAr: string;
  labelEn: string;
  valueAr: string;
  valueEn: string;
}

export interface Product {
  productId: string;
  categoryId: string;
  category?: Category;
  slug: string; // client-side route identifier (maps to sku or id)
  sku: string;
  nameAr: string;
  nameEn: string;
  descriptionAr: string;
  descriptionEn: string;
  price: number; // in EGP
  costPrice?: number;
  stockQuantity: number;
  reservedQuantity: number;
  availableStock: number; // calculated: stockQuantity - reservedQuantity
  isActive: boolean;
  isFeatured?: boolean;
  isBestSeller?: boolean;
  images: ProductImage[];
  specifications?: ProductSpecification[];
  primaryImage?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface ProductFilterParams {
  categorySlug?: string;
  categoryId?: string;
  searchQuery?: string;
  minPrice?: number;
  maxPrice?: number;
  isFeatured?: boolean;
  isBestSeller?: boolean;
  inStockOnly?: boolean;
  sortBy?: 'price-asc' | 'price-desc' | 'newest' | 'bestseller';
  page?: number;
  limit?: number;
}

// ============================================================================
// 3. Shopping Cart (public.carts, public.cart_items)
// ============================================================================

export interface CartItem {
  cartItemId: string; // unique item id (matches productId for single SKU constraint)
  productId: string;
  product: Product;
  quantity: number;
  addedAt: string;
}

export interface Cart {
  cartId?: string;
  items: CartItem[];
  subtotal: number;
  discountTotal: number;
  shippingFee: number;
  total: number;
  freeShippingThreshold: number; // e.g. 2500 EGP
  amountForFreeShipping: number; // calculated: Math.max(0, threshold - subtotal)
}

// ============================================================================
// 4. Customers & Addresses (public.customers, public.customer_addresses)
// ============================================================================

export interface CustomerAddress {
  addressId?: string;
  governorate: string;
  cityArea: string;
  detailedAddress: string;
  postalCode?: string;
  isDefault?: boolean;
}

export interface Customer {
  userId: string;
  fullName: string;
  phoneNumber: string;
  email?: string;
  isActive: boolean;
  address?: CustomerAddress | null;
  createdAt?: string;
}

// ============================================================================
// 5. Orders & Egyptian Shipping Zones (public.orders, public.order_items)
// ============================================================================

export type OrderStatus =
  | 'PENDING_CUSTOMER_CONFIRMATION'
  | 'CONFIRMED'
  | 'PREPARING'
  | 'SHIPPED'
  | 'DELIVERED'
  | 'DELIVERY_FAILED'
  | 'CANCELLED'
  | 'EXPIRED'
  | 'RETURNED'
  | 'EXCHANGED';

export type PaymentMethod =
  | 'CASH_ON_DELIVERY'
  | 'CARD'
  | 'INSTAPAY'
  | 'VODAFONE_CASH'
  | 'UNKNOWN';

export interface PaymobPaymentInitiation {
  paymentUrl: string;
  transactionId?: string;
  orderId: string;
  orderNumber: string;
}

export interface PaymentCallbackParams {
  success: boolean;
  orderNumber: string;
  transactionId?: string;
  errorMessage?: string;
}

export interface ShippingZone {
  zoneId: string;
  zoneNameAr: string;
  zoneNameEn: string;
  governorates: string[];
  fee: number; // in EGP
  estimatedDeliveryAr: string;
}

export interface CreateOrderRequest {
  customerName: string;
  customerPhone: string;
  alternativePhone?: string;
  shippingGovernorate: string;
  shippingCityArea: string;
  shippingDetailedAddress: string;
  paymentMethod: PaymentMethod;
  customerNotes?: string;
  items: {
    productId: string;
    quantity: number;
  }[];
}

export interface OrderItem {
  orderItemId: string;
  productId: string;
  productNameAr: string;
  productNameEn: string;
  productSku: string;
  unitPrice: number;
  quantity: number;
  totalPrice: number;
  imageUrl?: string;
}

export interface OrderStatusHistory {
  historyId?: string;
  previousStatus?: string | null;
  newStatus: string;
  statusDisplayAr?: string;
  statusDisplayEn?: string;
  reason?: string;
  createdAt: string;
}

export interface Order {
  orderId: string;
  orderNumber: string; // e.g. VAR-20261027-0102
  customerName: string;
  customerPhone: string;
  shippingGovernorate: string;
  shippingCityArea: string;
  shippingDetailedAddress: string;
  currency: 'EGP';
  subtotal: number;
  discountTotal: number;
  shippingFee: number;
  totalAmount: number;
  orderStatus: OrderStatus;
  statusDisplayAr?: string;
  statusDisplayEn?: string;
  shippingFeeStatus?: string;
  estimatedDeliveryAr?: string;
  confirmationDeadline?: string;
  paymentMethod: PaymentMethod;
  customerNotes?: string;
  adminNotes?: string;
  items: OrderItem[];
  statusHistory?: OrderStatusHistory[];
  createdAt: string;
  updatedAt: string;
}

// ============================================================================
// 6. Admin Portal DTOs (Matched with Spring Boot Admin Controllers)
// ============================================================================

export interface DashboardSummaryDto {
  totalRevenue: number;
  realizedRevenue?: number;
  pipelineRevenue?: number;
  grossOrderVolume?: number;
  totalOrders: number;
  pendingOrders: number;
  deliveredOrders: number;
  returnedOrders?: number;
  exchangedOrders?: number;
  lowStockProductsCount: number;
  totalCustomers: number;
}

export interface OrderStatusCountDto {
  allOrders: number;
  pendingConfirmation: number;
  confirmed: number;
  preparing: number;
  shipped: number;
  delivered: number;
  deliveryFailed: number;
  cancelled: number;
  expired: number;
  statusBreakdown?: Record<string, number>;
}

export interface DailySalesPointDto {
  date: string; // YYYY-MM-DD
  revenue: number;
  pipelineVolume?: number;
  grossVolume?: number;
  ordersCount: number;
}

export interface SalesAnalyticsDto {
  periodDays: number;
  totalPeriodRevenue: number;
  totalPeriodPipelineVolume?: number;
  totalPeriodGrossVolume?: number;
  totalPeriodOrders: number;
  timeline: DailySalesPointDto[];
}

export interface AdminCustomerSummaryDto {
  customerId: string;
  userAccountId?: number | null;
  fullName: string;
  email?: string | null;
  phoneNumber?: string | null;
  governorate?: string | null;
  cityArea?: string | null;
  isActive: boolean;
  totalOrders: number;
  totalSpent: number;
  createdAt?: string;
}

export interface PagedAdminCustomersResponse {
  customers: AdminCustomerSummaryDto[];
  totalElements: number;
  totalPages: number;
  currentPage: number;
  pageSize: number;
}

export interface AdminCustomerDetailDto {
  customerId: string;
  userAccountId?: number | null;
  fullName: string;
  email?: string | null;
  phoneNumber?: string | null;
  isActive: boolean;
  governorate?: string | null;
  cityArea?: string | null;
  detailedAddress?: string | null;
  totalOrders: number;
  totalSpent: number;
  createdAt?: string;
  updatedAt?: string;
}

export interface ToggleStatusRequest {
  isActive: boolean;
}

