package com.varellion.store.order.service;

import com.varellion.store.admin.order.dto.CreateReturnReceiptRequest;
import com.varellion.store.admin.order.dto.ReturnReceiptDto;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.common.exception.BusinessException;
import com.varellion.store.common.exception.ResourceNotFoundException;
import com.varellion.store.order.entity.InventoryMovement;
import com.varellion.store.order.entity.InventoryMovementType;
import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderItem;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.entity.OrderStatusHistory;
import com.varellion.store.order.entity.ReturnReceipt;
import com.varellion.store.order.entity.ReturnReceiptItem;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import com.varellion.store.order.repository.ReturnReceiptItemRepository;
import com.varellion.store.order.repository.ReturnReceiptRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Service managing auditable warehouse return receipts, selective restocking of
 * sellable units, damaged-unit write-off logging, and inventory movement ledger records.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReturnReceiptService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final ReturnReceiptRepository returnReceiptRepository;
    private final ReturnReceiptItemRepository returnReceiptItemRepository;
    private final InventoryMovementRepository inventoryMovementRepository;

    /**
     * Records a physical warehouse return receipt for an eligible post-shipment order,
     * selectively increments stockQuantity for sellable units, logs damaged units,
     * and enforces idempotency and cumulative over-return guards under pessimistic locks.
     */
    @Transactional
    public ReturnReceiptDto restockOrderItems(
            String orderNumber,
            String idempotencyKey,
            CreateReturnReceiptRequest request,
            Long actorId
    ) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new BusinessException("رقم الطلب مطلوب", HttpStatus.BAD_REQUEST);
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException("مفتاح عدم التكرار (Idempotency-Key) مطلوب", HttpStatus.BAD_REQUEST);
        }

        String cleanNumber = orderNumber.trim().toUpperCase();
        String cleanKey = idempotencyKey.trim();
        if (cleanKey.length() > 128) {
            throw new BusinessException("طول مفتاح عدم التكرار (Idempotency-Key) يجب ألا يتجاوز 128 حرفاً", HttpStatus.BAD_REQUEST);
        }

        // 1. Check DB idempotency key FIRST before acquiring locks
        Optional<ReturnReceipt> existingBeforeLock = returnReceiptRepository.findByIdempotencyKey(cleanKey);
        if (existingBeforeLock.isPresent()) {
            return handleExistingIdempotencyReceipt(existingBeforeLock.get(), cleanNumber);
        }

        // 2. Acquire pessimistic write lock on the Order
        Order order = orderRepository.findByOrderNumberWithDetailsForUpdate(cleanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("لم نتمكن من العثور على الطلب رقم " + cleanNumber));

        // Re-check idempotency key under the Order lock to prevent race on concurrent identical replays
        Optional<ReturnReceipt> existingUnderLock = returnReceiptRepository.findByIdempotencyKey(cleanKey);
        if (existingUnderLock.isPresent()) {
            return handleExistingIdempotencyReceipt(existingUnderLock.get(), cleanNumber);
        }

        // 3. Verify order eligibility (RETURNED, EXCHANGED, or post-shipment CANCELLED)
        OrderStatus currentStatus = order.getOrderStatus();
        boolean eligible = currentStatus == OrderStatus.RETURNED
                || currentStatus == OrderStatus.EXCHANGED
                || (currentStatus == OrderStatus.CANCELLED && wasOrderShipped(order));

        if (!eligible) {
            throw new BusinessException(
                    "لا يمكن تسجيل إيصال استلام مرتجع لطلب في حالة '" + OrderService.getStatusDisplayAr(currentStatus) + "'",
                    HttpStatus.BAD_REQUEST
            );
        }

        // 4. Validate request payload and line items
        if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw new BusinessException("يجب تحديد بند واحد على الأقل لإيصال الاستلام", HttpStatus.BAD_REQUEST);
        }

        Map<UUID, OrderItem> orderItemsById = new HashMap<>();
        if (order.getItems() != null) {
            for (OrderItem oi : order.getItems()) {
                if (oi.getOrderItemId() != null) {
                    orderItemsById.put(oi.getOrderItemId(), oi);
                }
            }
        }

        Set<UUID> seenOrderItemIds = new HashSet<>();
        Map<UUID, Integer> sellableByProduct = new TreeMap<>();
        List<ValidatedReceiptLine> validatedLines = new ArrayList<>();

        for (CreateReturnReceiptRequest.ReturnReceiptItemRequest itemReq : request.getItems()) {
            if (itemReq == null || itemReq.getOrderItemId() == null) {
                throw new BusinessException("معرف بند الطلب مطلوب", HttpStatus.BAD_REQUEST);
            }
            if (!seenOrderItemIds.add(itemReq.getOrderItemId())) {
                throw new BusinessException("لا يمكن تكرار نفس بند الطلب في إيصال الاستلام الواحد", HttpStatus.BAD_REQUEST);
            }

            OrderItem orderItem = orderItemsById.get(itemReq.getOrderItemId());
            if (orderItem == null) {
                throw new BusinessException("بند الطلب غير تابع لهذا الطلب: " + itemReq.getOrderItemId(), HttpStatus.BAD_REQUEST);
            }

            if (itemReq.getAcceptedSellableQty() == null || itemReq.getDamagedQty() == null) {
                throw new BusinessException("الكميات الصالحة والتالفة مطلوبة", HttpStatus.BAD_REQUEST);
            }
            int sellableQty = itemReq.getAcceptedSellableQty();
            int damagedQty = itemReq.getDamagedQty();

            if (sellableQty < 0 || damagedQty < 0) {
                throw new BusinessException("الكميات المستلمة لا يمكن أن تكون سالبة", HttpStatus.BAD_REQUEST);
            }
            int requestedTotal = sellableQty + damagedQty;
            if (requestedTotal <= 0) {
                throw new BusinessException("يجب أن يكون إجمالي الكمية الصالحة والتالفة لكل بند أكبر من الصفر", HttpStatus.BAD_REQUEST);
            }

            // 5. Double-restocking / cumulative over-return guard under Order lock
            Integer priorProcessedObj = returnReceiptItemRepository.sumProcessedQuantityByOrderItemId(orderItem.getOrderItemId());
            int priorProcessed = priorProcessedObj != null ? priorProcessedObj : 0;
            int orderedQty = orderItem.getQuantity() != null ? orderItem.getQuantity() : 0;

            if (priorProcessed + requestedTotal > orderedQty) {
                throw new BusinessException(
                        String.format(
                                "الكمية الإجمالية المستلمة (%d) تتجاوز الكمية المطلوبة (%d) للبند '%s'",
                                priorProcessed + requestedTotal, orderedQty, orderItem.getSku()
                        ),
                        HttpStatus.BAD_REQUEST
                );
            }

            if (orderItem.getProduct() == null || orderItem.getProduct().getProductId() == null) {
                throw new BusinessException("لا يمكن تسجيل حركة مخزون لبند غير مرتبط بمنتج في الكتالوج", HttpStatus.BAD_REQUEST);
            }

            UUID productId = orderItem.getProduct().getProductId();
            sellableByProduct.merge(productId, sellableQty, Integer::sum);

            String cleanConditionNotes = (itemReq.getConditionNotes() != null && !itemReq.getConditionNotes().isBlank())
                    ? itemReq.getConditionNotes().trim()
                    : null;

            validatedLines.add(new ValidatedReceiptLine(orderItem, productId, sellableQty, damagedQty, cleanConditionNotes));
        }

        // 6. Deadlock-free product locking in strict ascending UUID order
        Map<UUID, Product> lockedProducts = new HashMap<>();
        for (Map.Entry<UUID, Integer> entry : sellableByProduct.entrySet()) {
            UUID productId = entry.getKey();
            int totalSellableForProduct = entry.getValue();

            Product product = productRepository.findByIdForUpdate(productId)
                    .orElseThrow(() -> new ResourceNotFoundException("المنتج المطلوب غير موجود: " + productId));

            if (totalSellableForProduct > 0) {
                int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
                product.setStockQuantity(currentStock + totalSellableForProduct);
                product = productRepository.saveAndFlush(product);
            }
            lockedProducts.put(productId, product);
        }

        // 7. Persist ReturnReceipt & ReturnReceiptItems
        String cleanWarehouseNotes = (request.getWarehouseNotes() != null && !request.getWarehouseNotes().isBlank())
                ? request.getWarehouseNotes().trim()
                : null;

        ReturnReceipt receipt = ReturnReceipt.builder()
                .order(order)
                .idempotencyKey(cleanKey)
                .receivedBy(actorId)
                .warehouseNotes(cleanWarehouseNotes)
                .items(new ArrayList<>())
                .build();

        int totalSellable = 0;
        int totalDamaged = 0;
        for (ValidatedReceiptLine line : validatedLines) {
            Product lockedProduct = lockedProducts.get(line.productId());
            ReturnReceiptItem receiptItem = ReturnReceiptItem.builder()
                    .returnReceipt(receipt)
                    .orderItem(line.orderItem())
                    .product(lockedProduct)
                    .acceptedSellableQty(line.sellableQty())
                    .damagedQty(line.damagedQty())
                    .conditionNotes(line.conditionNotes())
                    .build();
            receipt.getItems().add(receiptItem);
            totalSellable += line.sellableQty();
            totalDamaged += line.damagedQty();
        }

        ReturnReceipt savedReceipt = returnReceiptRepository.saveAndFlush(receipt);

        // 8. Persist InventoryMovement ledger rows
        for (ValidatedReceiptLine line : validatedLines) {
            Product product = lockedProducts.get(line.productId());
            int stockAfter = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
            int reservedAfter = product.getReservedQuantity() != null ? product.getReservedQuantity() : 0;

            if (line.sellableQty() > 0) {
                InventoryMovement restockMovement = InventoryMovement.builder()
                        .product(product)
                        .order(order)
                        .receipt(savedReceipt)
                        .movementType(InventoryMovementType.RETURN_RESTOCKED)
                        .quantityDelta(line.sellableQty())
                        .reservedDelta(0)
                        .stockAfter(stockAfter)
                        .reservedAfter(reservedAfter)
                        .actorId(actorId)
                        .reason(buildMovementReason("إعادة تخزين مرتجع سليم", cleanNumber, line.conditionNotes(), cleanWarehouseNotes))
                        .build();
                inventoryMovementRepository.save(restockMovement);
            }

            if (line.damagedQty() > 0) {
                InventoryMovement damagedMovement = InventoryMovement.builder()
                        .product(product)
                        .order(order)
                        .receipt(savedReceipt)
                        .movementType(InventoryMovementType.RETURN_DAMAGED)
                        .quantityDelta(0)
                        .reservedDelta(0)
                        .stockAfter(stockAfter)
                        .reservedAfter(reservedAfter)
                        .actorId(actorId)
                        .reason(buildMovementReason(
                                "استلام مرتجع تالف (عدد: " + line.damagedQty() + ")",
                                cleanNumber,
                                line.conditionNotes(),
                                cleanWarehouseNotes
                        ))
                        .build();
                inventoryMovementRepository.save(damagedMovement);
            }
        }

        // 9. Append OrderStatusHistory audit entry without mutating OrderStatus
        String historyReason = String.format(
                "إيصال استلام مرتجع مستودع (%s): صالح لإعادة التخزين=%d، تالف=%d%s",
                savedReceipt.getReceiptId(),
                totalSellable,
                totalDamaged,
                cleanWarehouseNotes != null ? " | " + cleanWarehouseNotes : ""
        );
        OrderStatusHistory receiptHistory = OrderStatusHistory.builder()
                .order(order)
                .previousStatus(currentStatus.name())
                .newStatus(currentStatus.name())
                .actorId(actorId)
                .reason(historyReason)
                .createdAt(OffsetDateTime.now())
                .build();

        if (order.getStatusHistory() == null) {
            order.setStatusHistory(new ArrayList<>());
        }
        order.getStatusHistory().add(receiptHistory);
        orderRepository.save(order);

        log.info("[ReturnReceiptService] Recorded return receipt {} for order {} (sellable={}, damaged={}, actorId={})",
                savedReceipt.getReceiptId(), cleanNumber, totalSellable, totalDamaged, actorId);

        return mapToDto(savedReceipt, false);
    }

    /**
     * Retrieves all recorded warehouse return receipts for a given order number.
     */
    @Transactional(readOnly = true)
    public List<ReturnReceiptDto> getReturnReceiptsByOrderNumber(String orderNumber) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new BusinessException("رقم الطلب مطلوب", HttpStatus.BAD_REQUEST);
        }
        String cleanNumber = orderNumber.trim().toUpperCase();
        orderRepository.findByOrderNumberIgnoreCase(cleanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("لم نتمكن من العثور على الطلب رقم " + cleanNumber));

        return returnReceiptRepository.findByOrderNumberWithDetails(cleanNumber).stream()
                .map(receipt -> mapToDto(receipt, false))
                .toList();
    }

    private ReturnReceiptDto handleExistingIdempotencyReceipt(ReturnReceipt existing, String cleanNumber) {
        String existingOrderNumber = existing.getOrder() != null ? existing.getOrder().getOrderNumber() : null;
        if (existingOrderNumber != null && existingOrderNumber.equalsIgnoreCase(cleanNumber)) {
            log.info("[ReturnReceiptService] Idempotent replay for order {} with key {}", cleanNumber, existing.getIdempotencyKey());
            return mapToDto(existing, true);
        }
        throw new BusinessException(
                "مفتاح عدم التكرار (Idempotency-Key) مستخدم بالفعل لطلب آخر",
                HttpStatus.CONFLICT
        );
    }

    private boolean wasOrderShipped(Order order) {
        if (order.getShippedAt() != null) {
            return true;
        }
        if (order.getStatusHistory() == null) {
            return false;
        }
        return order.getStatusHistory().stream()
                .anyMatch(h -> h.getNewStatus() != null
                        && OrderStatus.SHIPPED.name().equalsIgnoreCase(h.getNewStatus().trim()));
    }

    private String buildMovementReason(String prefix, String orderNumber, String conditionNotes, String warehouseNotes) {
        StringBuilder sb = new StringBuilder(prefix)
                .append(" - طلب ")
                .append(orderNumber);
        if (conditionNotes != null) {
            sb.append(" | حالة البند: ").append(conditionNotes);
        } else if (warehouseNotes != null) {
            sb.append(" | ").append(warehouseNotes);
        }
        return sb.toString();
    }

    private ReturnReceiptDto mapToDto(ReturnReceipt receipt, boolean idempotentReplay) {
        List<ReturnReceiptDto.ReturnReceiptItemDto> itemDtos = receipt.getItems() != null
                ? receipt.getItems().stream()
                .map(item -> {
                    OrderItem oi = item.getOrderItem();
                    Product p = item.getProduct();
                    return ReturnReceiptDto.ReturnReceiptItemDto.builder()
                            .receiptItemId(item.getReceiptItemId())
                            .orderItemId(oi != null ? oi.getOrderItemId() : null)
                            .productId(p != null ? p.getProductId() : null)
                            .sku(oi != null ? oi.getSku() : (p != null ? p.getSku() : null))
                            .productNameAr(oi != null ? oi.getProductNameAr() : (p != null ? p.getNameAr() : null))
                            .productNameEn(oi != null ? oi.getProductNameEn() : (p != null ? p.getNameEn() : null))
                            .orderedQuantity(oi != null ? oi.getQuantity() : null)
                            .acceptedSellableQty(item.getAcceptedSellableQty())
                            .damagedQty(item.getDamagedQty())
                            .conditionNotes(item.getConditionNotes())
                            .build();
                })
                .toList()
                : List.of();

        return ReturnReceiptDto.builder()
                .receiptId(receipt.getReceiptId())
                .orderId(receipt.getOrder() != null ? receipt.getOrder().getOrderId() : null)
                .orderNumber(receipt.getOrder() != null ? receipt.getOrder().getOrderNumber() : null)
                .idempotencyKey(receipt.getIdempotencyKey())
                .receivedBy(receipt.getReceivedBy())
                .warehouseNotes(receipt.getWarehouseNotes())
                .createdAt(receipt.getCreatedAt())
                .idempotentReplay(idempotentReplay)
                .items(itemDtos)
                .build();
    }

    private record ValidatedReceiptLine(
            OrderItem orderItem,
            UUID productId,
            int sellableQty,
            int damagedQty,
            String conditionNotes
    ) {
    }
}
