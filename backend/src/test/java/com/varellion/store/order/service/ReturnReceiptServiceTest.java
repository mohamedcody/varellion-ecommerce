package com.varellion.store.order.service;

import com.varellion.store.admin.order.dto.CreateReturnReceiptRequest;
import com.varellion.store.admin.order.dto.ReturnReceiptDto;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.common.exception.BusinessException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReturnReceiptServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ReturnReceiptRepository returnReceiptRepository;

    @Mock
    private ReturnReceiptItemRepository returnReceiptItemRepository;

    @Mock
    private InventoryMovementRepository inventoryMovementRepository;

    @InjectMocks
    private ReturnReceiptService returnReceiptService;

    private Product productA;
    private OrderItem orderItemA;
    private Order order;
    private UUID orderItemIdA;

    @BeforeEach
    void setUp() {
        UUID prodIdA = UUID.randomUUID();
        productA = Product.builder()
                .productId(prodIdA)
                .nameAr("ساعة فاريليون")
                .nameEn("Varellion Watch")
                .sku("VAR-W-01")
                .price(new BigDecimal("1500.00"))
                .stockQuantity(7)
                .reservedQuantity(0)
                .build();

        orderItemIdA = UUID.randomUUID();
        orderItemA = OrderItem.builder()
                .orderItemId(orderItemIdA)
                .product(productA)
                .productNameAr(productA.getNameAr())
                .productNameEn(productA.getNameEn())
                .sku(productA.getSku())
                .unitPrice(productA.getPrice())
                .quantity(3)
                .lineTotal(new BigDecimal("4500.00"))
                .build();

        order = Order.builder()
                .orderId(UUID.randomUUID())
                .orderNumber("VAR-20261202-0001")
                .orderStatus(OrderStatus.RETURNED)
                .shippedAt(OffsetDateTime.now().minusDays(2))
                .items(new ArrayList<>(List.of(orderItemA)))
                .statusHistory(new ArrayList<>())
                .build();
        orderItemA.setOrder(order);
    }

    @Test
    @DisplayName("Rejects missing or blank Idempotency-Key with 400 BusinessException")
    void restockOrderItems_RejectsMissingOrBlankIdempotencyKey() {
        CreateReturnReceiptRequest request = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemIdA)
                        .acceptedSellableQty(1)
                        .damagedQty(0)
                        .build()))
                .build();

        assertThatThrownBy(() -> returnReceiptService.restockOrderItems("VAR-20261202-0001", null, request, 1L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> returnReceiptService.restockOrderItems("VAR-20261202-0001", "   ", request, 1L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);

        verifyNoInteractions(orderRepository, productRepository, inventoryMovementRepository);
    }

    @Test
    @DisplayName("Idempotent replay on same order returns existing ReturnReceiptDto without mutating stock")
    void restockOrderItems_IdempotentReplay_SameOrder_ReturnsExistingWithoutStockChange() {
        UUID receiptId = UUID.randomUUID();
        ReturnReceipt existing = ReturnReceipt.builder()
                .receiptId(receiptId)
                .order(order)
                .idempotencyKey("idem-key-1")
                .receivedBy(10L)
                .warehouseNotes("Checked")
                .createdAt(OffsetDateTime.now())
                .items(List.of(ReturnReceiptItem.builder()
                        .receiptItemId(UUID.randomUUID())
                        .orderItem(orderItemA)
                        .product(productA)
                        .acceptedSellableQty(1)
                        .damagedQty(1)
                        .build()))
                .build();

        when(returnReceiptRepository.findByIdempotencyKey("idem-key-1")).thenReturn(Optional.of(existing));

        CreateReturnReceiptRequest request = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemIdA)
                        .acceptedSellableQty(1)
                        .damagedQty(1)
                        .build()))
                .build();

        ReturnReceiptDto dto = returnReceiptService.restockOrderItems("VAR-20261202-0001", "idem-key-1", request, 10L);

        assertThat(dto.isIdempotentReplay()).isTrue();
        assertThat(dto.getReceiptId()).isEqualTo(receiptId);
        assertThat(dto.getOrderNumber()).isEqualTo("VAR-20261202-0001");
        verifyNoInteractions(orderRepository, productRepository, inventoryMovementRepository);
    }

    @Test
    @DisplayName("Idempotency-Key already used on a different order throws 409 CONFLICT")
    void restockOrderItems_IdempotencyKeyUsedForDifferentOrder_ThrowsConflict() {
        Order otherOrder = Order.builder()
                .orderId(UUID.randomUUID())
                .orderNumber("VAR-20261202-9999")
                .build();
        ReturnReceipt existing = ReturnReceipt.builder()
                .receiptId(UUID.randomUUID())
                .order(otherOrder)
                .idempotencyKey("idem-key-shared")
                .build();

        when(returnReceiptRepository.findByIdempotencyKey("idem-key-shared")).thenReturn(Optional.of(existing));

        CreateReturnReceiptRequest request = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemIdA)
                        .acceptedSellableQty(1)
                        .damagedQty(0)
                        .build()))
                .build();

        assertThatThrownBy(() -> returnReceiptService.restockOrderItems("VAR-20261202-0001", "idem-key-shared", request, 10L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);

        verifyNoInteractions(orderRepository, productRepository, inventoryMovementRepository);
    }

    @Test
    @DisplayName("Rejects ineligible order statuses and pre-shipment CANCELLED with 400 BusinessException")
    void restockOrderItems_RejectsIneligibleStatusesAndPreShipmentCancelled() {
        CreateReturnReceiptRequest request = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemIdA)
                        .acceptedSellableQty(1)
                        .damagedQty(0)
                        .build()))
                .build();

        List<OrderStatus> ineligible = List.of(
                OrderStatus.PENDING_CUSTOMER_CONFIRMATION,
                OrderStatus.CONFIRMED,
                OrderStatus.PREPARING,
                OrderStatus.EXPIRED,
                OrderStatus.SHIPPED,
                OrderStatus.DELIVERY_FAILED,
                OrderStatus.DELIVERED,
                OrderStatus.CANCELLED
        );

        when(returnReceiptRepository.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(orderRepository.findByOrderNumberWithDetailsForUpdate("VAR-20261202-0001")).thenReturn(Optional.of(order));

        for (OrderStatus st : ineligible) {
            order.setOrderStatus(st);
            order.setShippedAt(null);
            order.setStatusHistory(new ArrayList<>());

            assertThatThrownBy(() -> returnReceiptService.restockOrderItems("VAR-20261202-0001", "key-" + st.name(), request, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
        }

        verify(productRepository, never()).saveAndFlush(any());
        verify(inventoryMovementRepository, never()).save(any());
    }

    @Test
    @DisplayName("Partial return + damaged units increments stock by sellable only and logs RETURN_RESTOCKED + RETURN_DAMAGED")
    void restockOrderItems_PartialAndDamaged_RestocksSellableAndLogsBothMovements() {
        when(returnReceiptRepository.findByIdempotencyKey("key-partial")).thenReturn(Optional.empty());
        when(orderRepository.findByOrderNumberWithDetailsForUpdate("VAR-20261202-0001")).thenReturn(Optional.of(order));
        when(returnReceiptItemRepository.sumProcessedQuantityByOrderItemId(orderItemIdA)).thenReturn(0);
        when(productRepository.findByIdForUpdate(productA.getProductId())).thenReturn(Optional.of(productA));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(returnReceiptRepository.saveAndFlush(any(ReturnReceipt.class))).thenAnswer(inv -> {
            ReturnReceipt r = inv.getArgument(0);
            r.setReceiptId(UUID.randomUUID());
            return r;
        });
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateReturnReceiptRequest request = CreateReturnReceiptRequest.builder()
                .warehouseNotes("فحص المرتجع في المخزن")
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemIdA)
                        .acceptedSellableQty(1)
                        .damagedQty(1)
                        .conditionNotes("قطعة سليمة وقطعة بها خدش")
                        .build()))
                .build();

        ReturnReceiptDto dto = returnReceiptService.restockOrderItems("VAR-20261202-0001", "key-partial", request, 42L);

        assertThat(dto.isIdempotentReplay()).isFalse();
        assertThat(dto.getReceivedBy()).isEqualTo(42L);
        assertThat(productA.getStockQuantity()).isEqualTo(8); // 7 + 1 (not +2!)
        assertThat(productA.getReservedQuantity()).isZero();

        ArgumentCaptor<InventoryMovement> movementCaptor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository, times(2)).save(movementCaptor.capture());

        List<InventoryMovement> movements = movementCaptor.getAllValues();
        assertThat(movements.get(0).getMovementType()).isEqualTo(InventoryMovementType.RETURN_RESTOCKED);
        assertThat(movements.get(0).getQuantityDelta()).isEqualTo(1);
        assertThat(movements.get(0).getStockAfter()).isEqualTo(8);
        assertThat(movements.get(0).getActorId()).isEqualTo(42L);

        assertThat(movements.get(1).getMovementType()).isEqualTo(InventoryMovementType.RETURN_DAMAGED);
        assertThat(movements.get(1).getQuantityDelta()).isZero();
        assertThat(movements.get(1).getStockAfter()).isEqualTo(8);
        assertThat(movements.get(1).getActorId()).isEqualTo(42L);

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.RETURNED);
        assertThat(order.getStatusHistory()).anyMatch(h ->
                "RETURNED".equals(h.getPreviousStatus())
                        && "RETURNED".equals(h.getNewStatus())
                        && Long.valueOf(42L).equals(h.getActorId()));
    }

    @Test
    @DisplayName("Allows restocking post-shipment CANCELLED order identified via legacy SHIPPED history entry")
    void restockOrderItems_AllowsPostShipmentCancelledViaHistory() {
        order.setOrderStatus(OrderStatus.CANCELLED);
        order.setShippedAt(null);
        order.setStatusHistory(new ArrayList<>(List.of(
                OrderStatusHistory.builder().previousStatus("CONFIRMED").newStatus("SHIPPED").build(),
                OrderStatusHistory.builder().previousStatus("SHIPPED").newStatus("CANCELLED").build()
        )));

        when(returnReceiptRepository.findByIdempotencyKey("key-legacy-cancel")).thenReturn(Optional.empty());
        when(orderRepository.findByOrderNumberWithDetailsForUpdate("VAR-20261202-0001")).thenReturn(Optional.of(order));
        when(returnReceiptItemRepository.sumProcessedQuantityByOrderItemId(orderItemIdA)).thenReturn(0);
        when(productRepository.findByIdForUpdate(productA.getProductId())).thenReturn(Optional.of(productA));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(returnReceiptRepository.saveAndFlush(any(ReturnReceipt.class))).thenAnswer(inv -> {
            ReturnReceipt r = inv.getArgument(0);
            r.setReceiptId(UUID.randomUUID());
            return r;
        });
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateReturnReceiptRequest request = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemIdA)
                        .acceptedSellableQty(3)
                        .damagedQty(0)
                        .build()))
                .build();

        ReturnReceiptDto dto = returnReceiptService.restockOrderItems("VAR-20261202-0001", "key-legacy-cancel", request, 9L);

        assertThat(dto.isIdempotentReplay()).isFalse();
        assertThat(productA.getStockQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("Cumulative over-return guard rejects when priorProcessed + requested > orderedQuantity")
    void restockOrderItems_CumulativeOverReturn_ThrowsBadRequest() {
        when(returnReceiptRepository.findByIdempotencyKey("key-over")).thenReturn(Optional.empty());
        when(orderRepository.findByOrderNumberWithDetailsForUpdate("VAR-20261202-0001")).thenReturn(Optional.of(order));
        when(returnReceiptItemRepository.sumProcessedQuantityByOrderItemId(orderItemIdA)).thenReturn(2);

        CreateReturnReceiptRequest request = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemIdA)
                        .acceptedSellableQty(1)
                        .damagedQty(1) // 2 + 2 = 4 > 3
                        .build()))
                .build();

        assertThatThrownBy(() -> returnReceiptService.restockOrderItems("VAR-20261202-0001", "key-over", request, 1L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);

        verify(productRepository, never()).saveAndFlush(any());
        verify(inventoryMovementRepository, never()).save(any());
    }

    @Test
    @DisplayName("Rejects duplicate orderItemId and items belonging to a different order")
    void restockOrderItems_RejectsDuplicateOrForeignOrderItemId() {
        when(returnReceiptRepository.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(orderRepository.findByOrderNumberWithDetailsForUpdate("VAR-20261202-0001")).thenReturn(Optional.of(order));

        CreateReturnReceiptRequest duplicateReq = CreateReturnReceiptRequest.builder()
                .items(List.of(
                        CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                                .orderItemId(orderItemIdA).acceptedSellableQty(1).damagedQty(0).build(),
                        CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                                .orderItemId(orderItemIdA).acceptedSellableQty(1).damagedQty(0).build()
                ))
                .build();

        assertThatThrownBy(() -> returnReceiptService.restockOrderItems("VAR-20261202-0001", "key-dup", duplicateReq, 1L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);

        CreateReturnReceiptRequest foreignReq = CreateReturnReceiptRequest.builder()
                .items(List.of(
                        CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                                .orderItemId(UUID.randomUUID()).acceptedSellableQty(1).damagedQty(0).build()
                ))
                .build();

        assertThatThrownBy(() -> returnReceiptService.restockOrderItems("VAR-20261202-0001", "key-foreign", foreignReq, 1L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Locks multiple products in strict ascending UUID order regardless of request item order")
    void restockOrderItems_LocksProductsInAscendingUuidOrder() {
        List<UUID> uuids = new ArrayList<>(List.of(UUID.randomUUID(), UUID.randomUUID()));
        uuids.sort(UUID::compareTo);
        UUID minId = uuids.get(0);
        UUID maxId = uuids.get(1);

        Product minProduct = Product.builder().productId(minId).sku("MIN").nameAr("أقل").nameEn("Min").stockQuantity(5).reservedQuantity(0).build();
        Product maxProduct = Product.builder().productId(maxId).sku("MAX").nameAr("أكبر").nameEn("Max").stockQuantity(5).reservedQuantity(0).build();

        UUID itemMinId = UUID.randomUUID();
        UUID itemMaxId = UUID.randomUUID();
        OrderItem itemMin = OrderItem.builder().orderItemId(itemMinId).order(order).product(minProduct).sku("MIN").quantity(2).build();
        OrderItem itemMax = OrderItem.builder().orderItemId(itemMaxId).order(order).product(maxProduct).sku("MAX").quantity(2).build();
        order.setItems(new ArrayList<>(List.of(itemMax, itemMin)));

        when(returnReceiptRepository.findByIdempotencyKey("key-order")).thenReturn(Optional.empty());
        when(orderRepository.findByOrderNumberWithDetailsForUpdate("VAR-20261202-0001")).thenReturn(Optional.of(order));
        when(returnReceiptItemRepository.sumProcessedQuantityByOrderItemId(any())).thenReturn(0);
        when(productRepository.findByIdForUpdate(minId)).thenReturn(Optional.of(minProduct));
        when(productRepository.findByIdForUpdate(maxId)).thenReturn(Optional.of(maxProduct));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(returnReceiptRepository.saveAndFlush(any(ReturnReceipt.class))).thenAnswer(inv -> {
            ReturnReceipt r = inv.getArgument(0);
            r.setReceiptId(UUID.randomUUID());
            return r;
        });
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        // Request passes maxProduct before minProduct
        CreateReturnReceiptRequest request = CreateReturnReceiptRequest.builder()
                .items(List.of(
                        CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                                .orderItemId(itemMaxId).acceptedSellableQty(1).damagedQty(0).build(),
                        CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                                .orderItemId(itemMinId).acceptedSellableQty(2).damagedQty(0).build()
                ))
                .build();

        returnReceiptService.restockOrderItems("VAR-20261202-0001", "key-order", request, 1L);

        InOrder inOrder = inOrder(productRepository);
        inOrder.verify(productRepository).findByIdForUpdate(minId);
        inOrder.verify(productRepository).findByIdForUpdate(maxId);

        assertThat(minProduct.getStockQuantity()).isEqualTo(7);
        assertThat(maxProduct.getStockQuantity()).isEqualTo(6);
    }
}
