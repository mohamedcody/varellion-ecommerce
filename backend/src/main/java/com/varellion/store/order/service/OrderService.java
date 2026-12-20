package com.varellion.store.order.service;

import com.varellion.store.admin.order.dto.OrderStatusCountDto;
import com.varellion.store.admin.order.dto.PagedOrdersResponse;
import com.varellion.store.admin.order.dto.UpdateDeliveryAddressRequest;
import com.varellion.store.cart.service.CartService;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.entity.ProductImage;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.common.exception.BusinessException;
import com.varellion.store.common.exception.ResourceNotFoundException;
import com.varellion.store.customer.entity.Customer;
import com.varellion.store.customer.service.CustomerService;
import com.varellion.store.order.dto.CreateOrderRequest;
import com.varellion.store.order.dto.OrderItemDto;
import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.dto.OrderStatusHistoryDto;
import com.varellion.store.order.entity.InventoryMovement;
import com.varellion.store.order.entity.InventoryMovementType;
import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderItem;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.entity.OrderStatusHistory;
import com.varellion.store.order.entity.PaymentMethod;
import com.varellion.store.order.entity.ShippingFeeStatus;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import com.varellion.store.shipping.ShippingRateCatalog;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service managing order creation, retrieval, tracking, status transitions, and timeline generation.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final CustomerService customerService;
    private final ProductRepository productRepository;
    private final CartService cartService;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final OrderReservationService orderReservationService;

    @Value("${varellion.store.reservation-hours:24}")
    private int reservationHours = 24;

    /**
     * Normalizes Egyptian phone numbers into an 11-digit standard string (01XXXXXXXXX).
     * Handles +20, 0020, 20 prefixes, spaces, and hyphens.
     */
    public static String normalizeEgyptianPhone(String raw) {
        if (raw == null) return "";
        String digits = raw.replaceAll("\\D", "");
        if (digits.startsWith("0020")) {
            digits = "0" + digits.substring(4);
        } else if (digits.startsWith("20") && digits.length() == 12) {
            digits = "0" + digits.substring(2);
        } else if (!digits.startsWith("0") && digits.length() == 10 && (digits.startsWith("10") || digits.startsWith("11") || digits.startsWith("12") || digits.startsWith("15"))) {
            digits = "0" + digits;
        }
        return digits;
    }

    /**
     * Calculates the estimated delivery duration according to the customer's governorate.
     */
    public String calculateEstimatedDelivery(String governorate) {
        return ShippingRateCatalog.calculateEstimatedDelivery(governorate);
    }

    /**
     * Calculates authoritative shipping fee according to customer governorate and subtotal.
     * Orders >= 2500 EGP receive free shipping.
     */
    public BigDecimal calculateAuthoritativeShippingFee(String governorate, BigDecimal subtotal) {
        return ShippingRateCatalog.calculateAuthoritativeShippingFee(governorate, subtotal);
    }

    /**
     * Authoritative order placement:
     * 1. Resolves authenticated customer profile.
     * 2. Acquires pessimistic write lock on products and verifies available inventory.
     * 3. Calculates authoritative server-side financials and shipping.
     * 4. Persists immutable Order, OrderItem, and OrderStatusHistory records.
     * 5. Clears authenticated customer's cart.
     */
    @Transactional
    public OrderResponseDto createOrder(String userEmail, CreateOrderRequest request) {
        if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw new IllegalArgumentException("يجب أن يحتوي الطلب على منتج واحد على الأقل");
        }

        // 1. Validate against duplicate product IDs in the order request
        long uniqueProductCount = request.getItems().stream()
                .map(CreateOrderRequest.CreateOrderItemRequest::getProductId)
                .distinct()
                .count();
        if (uniqueProductCount != request.getItems().size()) {
            throw new IllegalArgumentException("لا يمكن تكرار نفس المنتج في بنود الطلب الواحد");
        }

        // Parse and validate payment method before locking inventory
        PaymentMethod paymentMethod = PaymentMethod.fromCheckoutInput(request.getPaymentMethod());

        // 2. Resolve Customer profile
        Customer customer;
        if (userEmail != null && !userEmail.isBlank()) {
            customer = customerService.getOrCreateCustomerForUser(userEmail, request.getCustomerName());
        } else {
            customer = customerService.getOrCreateGuestCustomer(request.getCustomerName(), request.getCustomerPhone());
        }

        // 3. Lock and verify stock for each requested product in deterministic sorted order (Deadlock Prevention)
        List<CreateOrderRequest.CreateOrderItemRequest> sortedItems = request.getItems().stream()
                .sorted(Comparator.comparing(CreateOrderRequest.CreateOrderItemRequest::getProductId))
                .toList();

        List<OrderItem> orderItems = new ArrayList<>();
        List<PendingInventoryMovement> pendingMovements = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;

        for (CreateOrderRequest.CreateOrderItemRequest itemReq : sortedItems) {
            Product product = productRepository.findByIdForUpdate(itemReq.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("المنتج المطلوب غير موجود: " + itemReq.getProductId()));

            if (!Boolean.TRUE.equals(product.getIsActive())) {
                throw new IllegalArgumentException("المنتج '" + product.getNameAr() + "' غير متاح للشراء حالياً.");
            }

            int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
            int currentReserved = product.getReservedQuantity() != null ? product.getReservedQuantity() : 0;
            int availableStock = currentStock - currentReserved;

            if (availableStock < itemReq.getQuantity()) {
                throw new IllegalArgumentException("الكمية المطلوبة من المنتج '" + product.getNameAr() + "' غير متوفرة في المخزون (المتبقي: " + Math.max(0, availableStock) + ")");
            }

            // Increment reserved quantity
            int newReserved = currentReserved + itemReq.getQuantity();
            product.setReservedQuantity(newReserved);
            productRepository.save(product);

            pendingMovements.add(new PendingInventoryMovement(
                    product,
                    InventoryMovementType.RESERVATION_CREATED,
                    0,
                    itemReq.getQuantity(),
                    currentStock,
                    newReserved
            ));

            BigDecimal lineTotal = product.getPrice().multiply(BigDecimal.valueOf(itemReq.getQuantity()));
            subtotal = subtotal.add(lineTotal);

            OrderItem orderItem = OrderItem.builder()
                    .product(product)
                    .productNameAr(product.getNameAr())
                    .productNameEn(product.getNameEn())
                    .sku(product.getSku())
                    .unitPrice(product.getPrice())
                    .unitCost(product.getCostPrice() != null ? product.getCostPrice() : BigDecimal.ZERO)
                    .quantity(itemReq.getQuantity())
                    .lineTotal(lineTotal)
                    .build();

            orderItems.add(orderItem);
        }

        // 3. Compute Authoritative Financials
        BigDecimal shippingFee = calculateAuthoritativeShippingFee(request.getShippingGovernorate(), subtotal);
        BigDecimal discountTotal = BigDecimal.ZERO;
        BigDecimal totalAmount = subtotal.add(shippingFee).subtract(discountTotal);

        // 4. Generate Unique Order Number
        String orderNumber = generateUniqueOrderNumber();

        // 5. Notes handling
        String combinedNotes = request.getCustomerNotes();
        if (request.getAlternativePhone() != null && !request.getAlternativePhone().isBlank()) {
            String altNote = "هاتف بديل: " + request.getAlternativePhone().trim();
            combinedNotes = (combinedNotes != null && !combinedNotes.isBlank())
                    ? combinedNotes + " | " + altNote
                    : altNote;
        }

        OffsetDateTime confirmationDeadline = orderReservationService != null
                ? orderReservationService.calculateConfirmationDeadline()
                : OffsetDateTime.now(ZoneOffset.UTC).plusHours(reservationHours);

        // 6. Instantiate and Persist Order
        Order order = Order.builder()
                .orderNumber(orderNumber)
                .customer(customer)
                .customerName(request.getCustomerName().trim())
                .customerPhone(normalizeEgyptianPhone(request.getCustomerPhone()))
                .shippingGovernorate(request.getShippingGovernorate().trim())
                .shippingCityArea(request.getShippingCityArea().trim())
                .shippingDetailedAddress(request.getShippingDetailedAddress().trim())
                .currency("EGP")
                .subtotal(subtotal)
                .discountTotal(discountTotal)
                .shippingFee(shippingFee)
                .totalAmount(totalAmount)
                .paymentMethod(paymentMethod)
                .orderStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION)
                .shippingFeeStatus(ShippingFeeStatus.PENDING)
                .confirmationDeadline(confirmationDeadline)
                .customerNotes(combinedNotes)
                .adminNotes(null)
                .items(new ArrayList<>())
                .statusHistory(new ArrayList<>())
                .build();

        for (OrderItem oi : orderItems) {
            oi.setOrder(order);
            order.getItems().add(oi);
        }

        OrderStatusHistory initialHistory = OrderStatusHistory.builder()
                .order(order)
                .newStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION.name())
                .reason("تم تسجيل وتأكيد الطلب عبر المتجر")
                .build();
        order.getStatusHistory().add(initialHistory);

        Order savedOrder = orderRepository.save(order);
        recordInventoryMovements(
                pendingMovements,
                savedOrder,
                null,
                "حجز مخزون عند إنشاء الطلب " + savedOrder.getOrderNumber()
        );

        // 7. Clear customer cart upon authoritative order placement
        if (userEmail != null && !userEmail.isBlank()) {
            try {
                cartService.clearCart(userEmail);
            } catch (Exception ex) {
                log.warn("[OrderService] Failed to clear cart after order {}: {}", orderNumber, ex.getMessage());
            }
        }

        log.info("[OrderService] Successfully placed order {} for user {}", orderNumber, userEmail);
        return mapToDto(savedOrder);
    }

    private String generateUniqueOrderNumber() {
        String datePart = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        Long seq = orderRepository.getNextOrderNumberSequence();
        if (seq == null) {
            throw new IllegalStateException("Failed to generate next order number from sequence order_number_seq");
        }
        return "VAR-" + datePart + "-" + String.format("%04d", seq);
    }

    /**
     * Public guest tracking lookup: Requires exact orderNumber AND matching registered phone.
     */
    @Transactional(readOnly = true)
    public OrderResponseDto trackOrder(String orderNumber, String phone) {
        if (orderNumber == null || phone == null) {
            throw new ResourceNotFoundException("لم نتمكن من العثور على طلب مطابق لرقم الطلب ورقم الهاتف المدخلين.");
        }

        String cleanNumber = orderNumber.trim().toUpperCase();
        String normalizedInputPhone = normalizeEgyptianPhone(phone);

        Order order = orderRepository.findByOrderNumberWithDetails(cleanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("لم نتمكن من العثور على طلب مطابق لرقم الطلب ورقم الهاتف المدخلين."));

        String normalizedOrderPhone = normalizeEgyptianPhone(order.getCustomerPhone());

        if (!normalizedInputPhone.equals(normalizedOrderPhone)) {
            log.warn("[OrderTracking] Phone mismatch for order {}: input phone does not match stored phone", cleanNumber);
            throw new ResourceNotFoundException("لم نتمكن من العثور على طلب مطابق لرقم الطلب ورقم الهاتف المدخلين.");
        }

        return mapToDto(order);
    }

    /**
     * Retrieves paginated orders for administrative overview with optional status and search filtering.
     */
    @Transactional(readOnly = true)
    public PagedOrdersResponse getAdminOrders(int page, int limit, OrderStatus status, String search) {
        return getAdminOrders(page, limit, status, search, "createdAt", "DESC");
    }

    /**
     * Retrieves paginated orders for administrative overview with optional status, search, and dynamic sorting.
     */
    @Transactional(readOnly = true)
    public PagedOrdersResponse getAdminOrders(int page, int limit, OrderStatus status, String search, String sortBy, String sortDirection) {
        int sanitizedPage = Math.max(0, page);
        int sanitizedLimit = Math.max(1, Math.min(100, limit));

        String sortProperty = switch (sortBy != null ? sortBy.trim() : "") {
            case "totalAmount" -> "totalAmount";
            case "orderStatus" -> "orderStatus";
            default -> "createdAt";
        };
        Sort.Direction direction = "ASC".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(direction, sortProperty);

        Pageable pageable = PageRequest.of(sanitizedPage, sanitizedLimit, sort);

        String cleanSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        Page<Order> orderPage = orderRepository.findAdminOrders(status, cleanSearch, pageable);

        List<Order> pageOrders = orderPage.getContent();
        List<UUID> orderIds = pageOrders.stream()
                .map(Order::getOrderId)
                .filter(Objects::nonNull)
                .toList();

        Map<UUID, Order> hydratedOrdersById = new HashMap<>();
        if (!orderIds.isEmpty()) {
            List<Order> ordersWithItems = orderRepository.findByOrderIdInWithItemsAndProducts(orderIds);
            if (ordersWithItems != null) {
                for (Order hydrated : ordersWithItems) {
                    if (hydrated.getOrderId() != null) {
                        hydratedOrdersById.put(hydrated.getOrderId(), hydrated);
                    }
                }
            }

            List<Order> ordersWithHistory = orderRepository.findByOrderIdInWithStatusHistory(orderIds);
            if (ordersWithHistory != null) {
                for (Order hydrated : ordersWithHistory) {
                    if (hydrated.getOrderId() != null) {
                        hydratedOrdersById.putIfAbsent(hydrated.getOrderId(), hydrated);
                    }
                }
            }
        }

        List<OrderResponseDto> dtos = pageOrders.stream()
                .map(order -> hydratedOrdersById.getOrDefault(order.getOrderId(), order))
                .map(this::mapToDto)
                .collect(Collectors.toList());

        return new PagedOrdersResponse(
                dtos,
                orderPage.getTotalElements(),
                orderPage.getTotalPages(),
                orderPage.getNumber(),
                orderPage.getSize()
        );
    }

    /**
     * Retrieves full administrative order details by orderNumber.
     */
    @Transactional(readOnly = true)
    public OrderResponseDto getAdminOrderByNumber(String orderNumber) {
        Order order = orderRepository.findByOrderNumberWithDetails(orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("لم نتمكن من العثور على الطلب رقم " + orderNumber));
        return mapToDto(order);
    }

    /**
     * Retrieves paginated order history for the authenticated customer.
     */
    @Transactional(readOnly = true)
    public List<OrderResponseDto> getCustomerOrders(String usernameOrEmail, int page, int limit) {
        Customer customer = customerService.getOrCreateCustomerForUser(usernameOrEmail);
        int sanitizedLimit = Math.max(1, Math.min(100, limit));
        Pageable pageable = PageRequest.of(Math.max(0, page), sanitizedLimit);
        Page<Order> orderPage = orderRepository.findByCustomerUserIdOrderByCreatedAtDesc(customer.getUserId(), pageable);
        return orderPage.getContent().stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    /**
     * Retrieves a single order for the authenticated customer by order number.
     */
    @Transactional(readOnly = true)
    public OrderResponseDto getCustomerOrderByNumber(String usernameOrEmail, String orderNumber) {
        Customer customer = customerService.getOrCreateCustomerForUser(usernameOrEmail);
        Order order = orderRepository.findByCustomerUserIdAndOrderNumber(customer.getUserId(), orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("لم نتمكن من العثور على الطلب رقم " + orderNumber));
        return mapToDto(order);
    }

    /**
     * Maps Order entity to public/authenticated OrderResponseDto.
     */
    public OrderResponseDto mapToDto(Order order) {
        List<OrderItemDto> itemDtos = order.getItems() != null
                ? order.getItems().stream().map(this::mapItemToDto).collect(Collectors.toList())
                : Collections.emptyList();

        List<OrderStatusHistoryDto> historyDtos = order.getStatusHistory() != null
                ? order.getStatusHistory().stream()
                .sorted(Comparator.comparing(OrderStatusHistory::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::mapHistoryToDto)
                .collect(Collectors.toList())
                : new ArrayList<>();

        if (order.getOrderStatus() != null) {
            boolean hasCurrentStatus = historyDtos.stream()
                    .anyMatch(h -> h.getNewStatus() != null && order.getOrderStatus().name().equalsIgnoreCase(h.getNewStatus().trim()));
            if (!hasCurrentStatus) {
                historyDtos = new ArrayList<>(historyDtos);
                historyDtos.add(OrderStatusHistoryDto.builder()
                        .previousStatus(historyDtos.isEmpty() ? null : historyDtos.get(historyDtos.size() - 1).getNewStatus())
                        .newStatus(order.getOrderStatus().name())
                        .statusDisplayAr(getStatusDisplayAr(order.getOrderStatus()))
                        .statusDisplayEn(getStatusDisplayEn(order.getOrderStatus()))
                        .reason("حالة الطلب: " + getStatusDisplayAr(order.getOrderStatus()))
                        .createdAt(order.getUpdatedAt() != null ? order.getUpdatedAt() : order.getCreatedAt())
                        .build());
            }
        }

        return OrderResponseDto.builder()
                .orderId(order.getOrderId())
                .orderNumber(order.getOrderNumber())
                .customerName(order.getCustomerName())
                .customerPhone(order.getCustomerPhone())
                .shippingGovernorate(order.getShippingGovernorate())
                .shippingCityArea(order.getShippingCityArea())
                .shippingDetailedAddress(order.getShippingDetailedAddress())
                .currency(order.getCurrency())
                .subtotal(order.getSubtotal())
                .discountTotal(order.getDiscountTotal())
                .shippingFee(order.getShippingFee())
                .totalAmount(order.getTotalAmount())
                .paymentMethod(order.getPaymentMethod() != null ? order.getPaymentMethod().name() : PaymentMethod.UNKNOWN.name())
                .orderStatus(order.getOrderStatus())
                .statusDisplayAr(getStatusDisplayAr(order.getOrderStatus()))
                .statusDisplayEn(getStatusDisplayEn(order.getOrderStatus()))
                .shippingFeeStatus(order.getShippingFeeStatus())
                .estimatedDeliveryAr(order.getOrderStatus() == OrderStatus.DELIVERED
                        ? "تم التسليم بنجاح"
                        : calculateEstimatedDelivery(order.getShippingGovernorate()))
                .confirmationDeadline(order.getConfirmationDeadline())
                .customerNotes(order.getCustomerNotes())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .items(itemDtos)
                .statusHistory(historyDtos)
                .build();
    }

    /**
     * Programmatically updates an order's status and records the transition in status history.
     * Backward-compatible 3-argument overload delegating to actor-aware transition method.
     */
    @Transactional
    public OrderResponseDto updateOrderStatus(String orderNumber, OrderStatus newStatus, String reason) {
        return updateOrderStatus(orderNumber, newStatus, reason, (Long) null);
    }

    /**
     * Updates order lifecycle status with audit actor tracking, idempotency, and state machine validation.
     *
     * @param orderNumber The order identifier
     * @param newStatus   The target status
     * @param reason      Optional reason description
     * @param actorId     The Long ID of the admin/system actor initiating the transition
     * @return Updated order details
     */
    @Transactional
    public OrderResponseDto updateOrderStatus(String orderNumber, OrderStatus newStatus, String reason, Long actorId) {
        Order order = orderRepository.findByOrderNumberWithDetails(orderNumber.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("لم نتمكن من العثور على الطلب رقم " + orderNumber));

        OrderStatus currentStatus = order.getOrderStatus();

        // 1. Idempotency Check: immediate return without saving duplicate history
        if (currentStatus == newStatus) {
            log.info("[OrderService] Order {} is already in status {}. Idempotent no-op.", orderNumber, newStatus);
            return mapToDto(order);
        }

        // 2. State Machine Validation: prevent invalid and illogical backward transitions
        if (currentStatus != null && !currentStatus.canTransitionTo(newStatus)) {
            throw new BusinessException(String.format(
                    "لا يمكن تحويل حالة الطلب من '%s' إلى '%s'",
                    getStatusDisplayAr(currentStatus),
                    getStatusDisplayAr(newStatus)
            ));
        }

        // 3. Reconcile Inventory Stock & Reservations with Canonical Lock Ordering (Deadlock Prevention)
        // Inventory Policy (SEC-INV-01):
        // - Pre-shipment CANCELLED/EXPIRED releases reservedQuantity only.
        // - Pre-shipment -> SHIPPED deducts both stockQuantity and reservedQuantity.
        // - Post-shipment transitions (SHIPPED / DELIVERY_FAILED -> DELIVERY_FAILED / RETURNED / CANCELLED)
        //   MUST NOT auto-increment stockQuantity because status change alone does not prove physical
        //   warehouse receipt or sellable (non-damaged) condition.
        List<PendingInventoryMovement> pendingMovements = new ArrayList<>();
        if (order.getItems() != null && !order.getItems().isEmpty()) {
            boolean isPreShipmentState = currentStatus == OrderStatus.PENDING_CUSTOMER_CONFIRMATION
                    || currentStatus == OrderStatus.CONFIRMED
                    || currentStatus == OrderStatus.PREPARING;
            boolean isReleasingReserved = (newStatus == OrderStatus.CANCELLED || newStatus == OrderStatus.EXPIRED);
            boolean isDeductingPhysical = (newStatus == OrderStatus.SHIPPED || newStatus == OrderStatus.DELIVERED);

            if (isPreShipmentState && (isReleasingReserved || isDeductingPhysical)) {

                // Aggregate quantities by productId and sort in natural ascending order (Deadlock Prevention)
                Map<UUID, Integer> productQuantities = new TreeMap<>();
                Map<UUID, Product> fallbackProducts = new HashMap<>();

                for (OrderItem item : order.getItems()) {
                    if (item.getProduct() != null && item.getProduct().getProductId() != null) {
                        UUID prodId = item.getProduct().getProductId();
                        int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                        if (qty > 0) {
                            productQuantities.merge(prodId, qty, Integer::sum);
                            fallbackProducts.putIfAbsent(prodId, item.getProduct());
                        }
                    }
                }

                for (Map.Entry<UUID, Integer> entry : productQuantities.entrySet()) {
                    UUID prodId = entry.getKey();
                    int totalQty = entry.getValue();

                    Product product = productRepository.findByIdForUpdate(prodId)
                            .orElse(fallbackProducts.get(prodId));

                    if (product != null) {
                        int reserved = product.getReservedQuantity() != null ? product.getReservedQuantity() : 0;
                        int newReserved = Math.max(0, reserved - totalQty);
                        int reservedDelta = newReserved - reserved;
                        product.setReservedQuantity(newReserved);

                        int stock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
                        int newStock = stock;
                        int quantityDelta = 0;

                        if (isDeductingPhysical) {
                            newStock = Math.max(0, stock - totalQty);
                            quantityDelta = newStock - stock;
                            product.setStockQuantity(newStock);
                        }

                        productRepository.save(product);

                        pendingMovements.add(new PendingInventoryMovement(
                                product,
                                isDeductingPhysical
                                        ? InventoryMovementType.SHIPMENT_DEDUCTED
                                        : InventoryMovementType.RESERVATION_RELEASED,
                                quantityDelta,
                                reservedDelta,
                                newStock,
                                newReserved
                        ));
                    }
                }
            }
        }

        // 4. Apply state transition
        order.setOrderStatus(newStatus);
        if ((newStatus == OrderStatus.SHIPPED || newStatus == OrderStatus.DELIVERED)
                && order.getShippedAt() == null) {
            order.setShippedAt(OffsetDateTime.now());
        }

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(order)
                .previousStatus(currentStatus != null ? currentStatus.name() : null)
                .newStatus(newStatus.name())
                .reason(reason != null ? reason : "Status changed to " + newStatus.name())
                .actorId(actorId)
                .createdAt(OffsetDateTime.now())
                .build();

        if (order.getStatusHistory() == null) {
            order.setStatusHistory(new ArrayList<>());
        }
        order.getStatusHistory().add(history);
        Order savedOrder = orderRepository.save(order);
        recordInventoryMovements(pendingMovements, savedOrder, actorId, history.getReason());
        return mapToDto(savedOrder);
    }

    /**
     * Updates administrative operational notes on an order without affecting its lifecycle state.
     */
    @Transactional
    public OrderResponseDto updateAdminNotes(String orderNumber, String notes) {
        Order order = orderRepository.findByOrderNumberWithDetails(orderNumber.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("لم نتمكن من العثور على الطلب رقم " + orderNumber));

        order.setAdminNotes(notes != null && !notes.isBlank() ? notes.trim() : null);
        Order saved = orderRepository.save(order);
        return mapToDto(saved);
    }

    /**
     * Updates delivery address for an unfulfilled order, recalculating authoritative shipping fees if governorate changes.
     */
    @Transactional
    public OrderResponseDto updateOrderDeliveryAddress(String orderNumber, UpdateDeliveryAddressRequest request) {
        Order order = orderRepository.findByOrderNumberWithDetails(orderNumber.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("لم نتمكن من العثور على الطلب رقم " + orderNumber));

        OrderStatus status = order.getOrderStatus();
        if (status == OrderStatus.SHIPPED || status == OrderStatus.DELIVERED
                || status == OrderStatus.CANCELLED || status == OrderStatus.EXPIRED
                || status == OrderStatus.RETURNED || status == OrderStatus.EXCHANGED) {
            throw new BusinessException("لا يمكن تعديل عنوان الشحن لطلب في حالة: " + getStatusDisplayAr(status));
        }

        String oldGov = order.getShippingGovernorate();
        String newGov = request.getShippingGovernorate().trim();
        if (!newGov.equalsIgnoreCase(oldGov)) {
            BigDecimal newShippingFee = calculateAuthoritativeShippingFee(newGov, order.getSubtotal());
            order.setShippingFee(newShippingFee);
            order.setTotalAmount(order.getSubtotal().add(newShippingFee).subtract(order.getDiscountTotal()));
        }

        order.setShippingGovernorate(newGov);
        order.setShippingCityArea(request.getShippingCityArea().trim());
        order.setShippingDetailedAddress(request.getShippingDetailedAddress().trim());

        if (request.getCustomerPhone() != null && !request.getCustomerPhone().isBlank()) {
            order.setCustomerPhone(normalizeEgyptianPhone(request.getCustomerPhone()));
        }
        if (request.getCustomerName() != null && !request.getCustomerName().isBlank()) {
            order.setCustomerName(request.getCustomerName().trim());
        }

        Order saved = orderRepository.save(order);
        log.info("[OrderService] Updated delivery address for order {}", orderNumber);
        return mapToDto(saved);
    }

    /**
     * Securely converts an eligible unfulfilled order to Cash On Delivery (COD)
     * after online payment failure or cancellation.
     * Enforces ownership validation, idempotency, and valid state transitions.
     */
    @Transactional
    public OrderResponseDto convertToCashOnDelivery(String usernameOrEmail, com.varellion.store.order.dto.ConvertToCodRequest request) {
        if (request == null || request.getOrderNumber() == null || request.getOrderNumber().isBlank()) {
            throw new BusinessException("رقم الطلب مطلوب لإجراء التحويل");
        }

        String cleanNumber = request.getOrderNumber().trim().toUpperCase();
        Order order = orderRepository.findByOrderNumberWithDetails(cleanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("لم يتم العثور على الطلب رقم: " + cleanNumber));

        // 1. Ownership & Security verification
        if (usernameOrEmail != null && !usernameOrEmail.isBlank()) {
            Customer customer = customerService.getOrCreateCustomerForUser(usernameOrEmail);
            if (order.getCustomer() != null && order.getCustomer().getUserId() != null) {
                if (!order.getCustomer().getUserId().equals(customer.getUserId())) {
                    log.warn("[OrderService] Unauthorized COD conversion attempt for order {} by user {}", cleanNumber, usernameOrEmail);
                    throw new ResourceNotFoundException("لم يتم العثور على الطلب المطلوب");
                }
            } else {
                verifyGuestPhoneOwnership(order, request, cleanNumber);
            }
        } else {
            verifyGuestPhoneOwnership(order, request, cleanNumber);
        }

        // 2. Lifecycle status and eligibility check
        OrderStatus currentStatus = order.getOrderStatus();
        if (currentStatus == OrderStatus.SHIPPED || currentStatus == OrderStatus.DELIVERED
                || currentStatus == OrderStatus.CANCELLED || currentStatus == OrderStatus.EXPIRED
                || currentStatus == OrderStatus.RETURNED || currentStatus == OrderStatus.EXCHANGED) {
            throw new BusinessException("لا يمكن تحويل طريقة الدفع لطلب في حالة: " + getStatusDisplayAr(currentStatus));
        }

        // 3. Idempotency check: if already COD, return without duplicate operations
        //    Only inspect legacy adminNotes when paymentMethod is UNKNOWN (or unset).
        boolean alreadyCod = order.getPaymentMethod() == PaymentMethod.CASH_ON_DELIVERY
                || ((order.getPaymentMethod() == null || order.getPaymentMethod() == PaymentMethod.UNKNOWN)
                    && order.getAdminNotes() != null
                    && order.getAdminNotes().contains("CASH_ON_DELIVERY"));
        if (alreadyCod) {
            log.info("[OrderService] Order {} is already configured as CASH_ON_DELIVERY (idempotent request)", cleanNumber);
            if (order.getPaymentMethod() != PaymentMethod.CASH_ON_DELIVERY) {
                order.setPaymentMethod(PaymentMethod.CASH_ON_DELIVERY);
                order = orderRepository.save(order);
            }
            return mapToDto(order);
        }

        // 4. Update order payment method, notes, and status history
        order.setPaymentMethod(PaymentMethod.CASH_ON_DELIVERY);
        String updatedNotes = "طريقة الدفع: CASH_ON_DELIVERY (تم التحويل بعد تعذر السداد الإلكتروني)";
        if (order.getAdminNotes() != null && !order.getAdminNotes().isBlank()) {
            order.setAdminNotes(order.getAdminNotes() + " | " + updatedNotes);
        } else {
            order.setAdminNotes(updatedNotes);
        }

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(order)
                .previousStatus(currentStatus.name())
                .newStatus(currentStatus.name())
                .reason("تم تحويل طريقة الدفع إلى الدفع عند الاستلام (COD) بعد تعذر السداد الإلكتروني")
                .createdAt(OffsetDateTime.now())
                .build();

        if (order.getStatusHistory() == null) {
            order.setStatusHistory(new ArrayList<>());
        }
        order.getStatusHistory().add(history);

        Order saved = orderRepository.save(order);
        log.info("[OrderService] Order {} successfully converted to CASH_ON_DELIVERY", cleanNumber);

        return mapToDto(saved);
    }

    private void verifyGuestPhoneOwnership(
            Order order,
            com.varellion.store.order.dto.ConvertToCodRequest request,
            String cleanNumber
    ) {
        if (request.getPhone() == null || request.getPhone().isBlank()) {
            throw new BusinessException("رقم الهاتف المسجل مطلوب لتأكيد تحويل الطلب");
        }
        String inputPhone = normalizeEgyptianPhone(request.getPhone());
        String orderPhone = normalizeEgyptianPhone(order.getCustomerPhone());
        if (!inputPhone.equals(orderPhone)) {
            log.warn("[OrderService] Phone mismatch during guest COD conversion for order {}", cleanNumber);
            throw new ResourceNotFoundException("بيانات التحقق من الطلب غير متطابقة");
        }
    }

    /**
     * Retrieves aggregated count breakdown across order lifecycle statuses for administrative badges.
     */
    @Transactional(readOnly = true)
    public OrderStatusCountDto getOrderStatusStatistics() {
        Map<String, Long> breakdown = new java.util.HashMap<>();
        for (OrderStatus st : OrderStatus.values()) {
            breakdown.put(st.name(), 0L);
        }

        List<Object[]> rows = orderRepository.countOrdersGroupByStatus();
        long total = 0;
        if (rows != null) {
            for (Object[] row : rows) {
                if (row[0] instanceof OrderStatus st && row[1] instanceof Number cnt) {
                    breakdown.put(st.name(), cnt.longValue());
                    total += cnt.longValue();
                }
            }
        }

        return OrderStatusCountDto.builder()
                .allOrders(total)
                .pendingConfirmation(breakdown.getOrDefault(OrderStatus.PENDING_CUSTOMER_CONFIRMATION.name(), 0L))
                .confirmed(breakdown.getOrDefault(OrderStatus.CONFIRMED.name(), 0L))
                .preparing(breakdown.getOrDefault(OrderStatus.PREPARING.name(), 0L))
                .shipped(breakdown.getOrDefault(OrderStatus.SHIPPED.name(), 0L))
                .delivered(breakdown.getOrDefault(OrderStatus.DELIVERED.name(), 0L))
                .deliveryFailed(breakdown.getOrDefault(OrderStatus.DELIVERY_FAILED.name(), 0L))
                .cancelled(breakdown.getOrDefault(OrderStatus.CANCELLED.name(), 0L))
                .expired(breakdown.getOrDefault(OrderStatus.EXPIRED.name(), 0L))
                .statusBreakdown(breakdown)
                .build();
    }

    private OrderItemDto mapItemToDto(OrderItem item) {
        String mainImageUrl = null;
        if (item.getProduct() != null && item.getProduct().getImages() != null) {
            mainImageUrl = item.getProduct().getImages().stream()
                    .filter(img -> Boolean.TRUE.equals(img.getIsMain()))
                    .map(ProductImage::getImageUrl)
                    .findFirst()
                    .orElseGet(() -> item.getProduct().getImages().isEmpty() ? null : item.getProduct().getImages().get(0).getImageUrl());
        }

        return OrderItemDto.builder()
                .orderItemId(item.getOrderItemId())
                .productId(item.getProduct() != null ? item.getProduct().getProductId() : null)
                .productNameAr(item.getProductNameAr())
                .productNameEn(item.getProductNameEn())
                .productSku(item.getSku())
                .unitPrice(item.getUnitPrice())
                .quantity(item.getQuantity())
                .lineTotal(item.getLineTotal())
                .imageUrl(mainImageUrl)
                .build();
    }

    private OrderStatusHistoryDto mapHistoryToDto(OrderStatusHistory h) {
        OrderStatus newStatusEnum = null;
        String rawNewStatus = h.getNewStatus() != null ? h.getNewStatus().trim() : null;
        try {
            if (rawNewStatus != null) {
                newStatusEnum = OrderStatus.valueOf(rawNewStatus.toUpperCase());
            }
        } catch (IllegalArgumentException ignored) {}

        String canonicalNewStatus = newStatusEnum != null ? newStatusEnum.name() : rawNewStatus;
        String trimmedPreviousStatus = h.getPreviousStatus() != null ? h.getPreviousStatus().trim() : null;

        return OrderStatusHistoryDto.builder()
                .historyId(h.getHistoryId())
                .previousStatus(trimmedPreviousStatus)
                .newStatus(canonicalNewStatus)
                .statusDisplayAr(newStatusEnum != null ? getStatusDisplayAr(newStatusEnum) : rawNewStatus)
                .statusDisplayEn(newStatusEnum != null ? getStatusDisplayEn(newStatusEnum) : rawNewStatus)
                .reason(h.getReason())
                .createdAt(h.getCreatedAt())
                .build();
    }

    public static String getStatusDisplayAr(OrderStatus status) {
        if (status == null) return "غير محدد";
        return switch (status) {
            case PENDING_CUSTOMER_CONFIRMATION -> "تم استلام الطلب وبانتظار التأكيد";
            case CONFIRMED -> "تم تأكيد الطلب بنجاح";
            case PREPARING -> "قيد التجهيز الملكي والفحص";
            case SHIPPED -> "مع مندوب التوصيل";
            case DELIVERED -> "تم التسليم بنجاح";
            case DELIVERY_FAILED -> "تعذر التسليم (جاري إعادة المحاولة)";
            case CANCELLED -> "تم إلغاء الطلب";
            case EXPIRED -> "انتهت مهلة تأكيد الطلب";
            case RETURNED -> "تم استرجاع الطلب";
            case EXCHANGED -> "تم استبدال الطلب";
        };
    }

    public static String getStatusDisplayEn(OrderStatus status) {
        if (status == null) return "Unknown";
        return switch (status) {
            case PENDING_CUSTOMER_CONFIRMATION -> "Pending Confirmation";
            case CONFIRMED -> "Confirmed";
            case PREPARING -> "Preparing & Inspection";
            case SHIPPED -> "Out for Delivery";
            case DELIVERED -> "Delivered";
            case DELIVERY_FAILED -> "Delivery Failed";
            case CANCELLED -> "Cancelled";
            case EXPIRED -> "Expired";
            case RETURNED -> "Returned";
            case EXCHANGED -> "Exchanged";
        };
    }

    private void recordInventoryMovements(
            List<PendingInventoryMovement> pendingMovements,
            Order order,
            Long actorId,
            String reason
    ) {
        if (pendingMovements == null || pendingMovements.isEmpty()) {
            return;
        }
        for (PendingInventoryMovement pending : pendingMovements) {
            InventoryMovement movement = InventoryMovement.builder()
                    .product(pending.product())
                    .order(order)
                    .movementType(pending.movementType())
                    .quantityDelta(pending.quantityDelta())
                    .reservedDelta(pending.reservedDelta())
                    .stockAfter(pending.stockAfter())
                    .reservedAfter(pending.reservedAfter())
                    .actorId(actorId)
                    .reason(reason)
                    .build();
            inventoryMovementRepository.save(movement);
        }
    }

    private record PendingInventoryMovement(
            Product product,
            InventoryMovementType movementType,
            int quantityDelta,
            int reservedDelta,
            int stockAfter,
            int reservedAfter
    ) {
    }
}
