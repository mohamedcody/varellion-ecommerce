package com.varellion.store.order.service;

import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.CategoryRepository;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.customer.repository.CustomerRepository;
import com.varellion.store.order.dto.CreateOrderRequest;
import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.entity.InventoryMovement;
import com.varellion.store.order.entity.InventoryMovementType;
import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.entity.OrderStatusHistory;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.AdditionalAnswers;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

@SpringBootTest
@TestPropertySource(locations = "classpath:application-test.properties")
class ExpiredReservationIntegrationTest {

    @Autowired
    private OrderReservationService orderReservationService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private InventoryMovementRepository inventoryMovementRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectProvider<MeterRegistry> meterRegistryProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Category category;
    private Product primaryProduct;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        category = categoryRepository.save(Category.builder()
                .nameAr("إكسسوارات")
                .nameEn("Accessories")
                .slug("acc-" + suffix)
                .isActive(true)
                .build());

        primaryProduct = productRepository.save(Product.builder()
                .category(category)
                .nameAr("ساعة ذهبية")
                .nameEn("Gold Watch")
                .sku("VAR-EXP-" + suffix.toUpperCase())
                .price(new BigDecimal("1500.00"))
                .costPrice(new BigDecimal("800.00"))
                .stockQuantity(20)
                .reservedQuantity(0)
                .isActive(true)
                .images(new ArrayList<>())
                .build());
    }

    @AfterEach
    void tearDown() {
        inventoryMovementRepository.deleteAll();
        orderRepository.deleteAll();
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        customerRepository.deleteAll();
    }

    private Order createPendingOrder(Product product, int quantity, String phoneSuffix) {
        OrderResponseDto created = orderService.createOrder(null, CreateOrderRequest.builder()
                .customerName("عميل اختبار")
                .customerPhone("0101234" + phoneSuffix)
                .shippingGovernorate("القاهرة")
                .shippingCityArea("المعادي")
                .shippingDetailedAddress("شارع 9")
                .items(List.of(new CreateOrderRequest.CreateOrderItemRequest(product.getProductId(), quantity)))
                .build());
        return orderRepository.findByOrderNumberIgnoreCase(created.getOrderNumber()).orElseThrow();
    }

    @Test
    @DisplayName("cancelExpiredReservations expires only elapsed pending orders, preserves stockQuantity, and writes audit logs")
    void cancelExpiredReservations_ExpiresElapsedPendingOrdersOnly() {
        OffsetDateTime nowUtc = OffsetDateTime.now(ZoneOffset.UTC);

        // 1. Expired pending order with explicit confirmation_deadline > 24h elapsed (qty = 3)
        Order expiredDeadlineOrder = createPendingOrder(primaryProduct, 3, "0001");
        expiredDeadlineOrder.setConfirmationDeadline(nowUtc.minusHours(2));
        orderRepository.save(expiredDeadlineOrder);

        // 2. Legacy expired pending order with NULL confirmation_deadline and created_at > 24h ago (qty = 2)
        Order expiredLegacyOrder = createPendingOrder(primaryProduct, 2, "0002");
        expiredLegacyOrder.setConfirmationDeadline(null);
        orderRepository.save(expiredLegacyOrder);
        jdbcTemplate.update(
                "UPDATE public.orders SET created_at = ? WHERE order_id = ?",
                nowUtc.minusHours(26),
                expiredLegacyOrder.getOrderId()
        );

        // 3. Active pending order with future deadline (qty = 4) -> must NOT expire
        Order activePendingOrder = createPendingOrder(primaryProduct, 4, "0003");
        activePendingOrder.setConfirmationDeadline(nowUtc.plusHours(6));
        orderRepository.save(activePendingOrder);

        // 4. Confirmed order with past deadline (qty = 5) -> must NOT expire
        Order confirmedPastDeadlineOrder = createPendingOrder(primaryProduct, 5, "0004");
        confirmedPastDeadlineOrder.setConfirmationDeadline(nowUtc.minusHours(3));
        orderRepository.save(confirmedPastDeadlineOrder);
        orderService.updateOrderStatus(confirmedPastDeadlineOrder.getOrderNumber(), OrderStatus.CONFIRMED, "Confirmed", null);

        // Sanity check pre-cleanup inventory: 3 + 2 + 4 + 5 = 14 reserved
        Product beforeProduct = productRepository.findById(primaryProduct.getProductId()).orElseThrow();
        assertThat(beforeProduct.getStockQuantity()).isEqualTo(20);
        assertThat(beforeProduct.getReservedQuantity()).isEqualTo(14);

        // Execute cleanup
        OrderReservationService.CleanupResult result = orderReservationService.cancelExpiredReservations();

        assertThat(result.expiredOrdersCount()).isEqualTo(2);
        assertThat(result.releasedUnitsCount()).isEqualTo(5);
        assertThat(result.failedOrdersCount()).isZero();

        // Verify expired orders
        Order reloadedExpired1 = orderRepository.findByOrderNumberWithDetails(expiredDeadlineOrder.getOrderNumber()).orElseThrow();
        Order reloadedExpired2 = orderRepository.findByOrderNumberWithDetails(expiredLegacyOrder.getOrderNumber()).orElseThrow();
        assertThat(reloadedExpired1.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        assertThat(reloadedExpired2.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);

        // Verify OrderStatusHistory audit trail
        List<OrderStatusHistory> history1 = jdbcTemplate.query(
                "SELECT history_id, previous_status, new_status, reason, actor_id FROM public.order_status_history WHERE order_id = ? ORDER BY created_at ASC",
                (rs, rowNum) -> OrderStatusHistory.builder()
                        .historyId(UUID.fromString(rs.getString("history_id")))
                        .previousStatus(rs.getString("previous_status"))
                        .newStatus(rs.getString("new_status"))
                        .reason(rs.getString("reason"))
                        .actorId(rs.getObject("actor_id") != null ? rs.getLong("actor_id") : null)
                        .build(),
                expiredDeadlineOrder.getOrderId()
        );
        assertThat(history1).anySatisfy(h -> {
            assertThat(h.getPreviousStatus()).isEqualTo("PENDING_CUSTOMER_CONFIRMATION");
            assertThat(h.getNewStatus()).isEqualTo("EXPIRED");
            assertThat(h.getActorId()).isNull();
            assertThat(h.getReason()).contains("انتهت مهلة تأكيد الطلب تلقائياً");
        });

        // Verify active and confirmed orders are untouched
        Order reloadedActive = orderRepository.findById(activePendingOrder.getOrderId()).orElseThrow();
        Order reloadedConfirmed = orderRepository.findById(confirmedPastDeadlineOrder.getOrderId()).orElseThrow();
        assertThat(reloadedActive.getOrderStatus()).isEqualTo(OrderStatus.PENDING_CUSTOMER_CONFIRMATION);
        assertThat(reloadedConfirmed.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);

        // Verify reservedQuantity decreased by 5 (14 -> 9) while stockQuantity remained 20
        Product afterProduct = productRepository.findById(primaryProduct.getProductId()).orElseThrow();
        assertThat(afterProduct.getStockQuantity()).isEqualTo(20);
        assertThat(afterProduct.getReservedQuantity()).isEqualTo(9);

        // Verify InventoryMovement ledger entries
        List<InventoryMovement> movements1 = inventoryMovementRepository.findByOrderOrderIdOrderByCreatedAtAsc(expiredDeadlineOrder.getOrderId());
        assertThat(movements1).anySatisfy(m -> {
            assertThat(m.getMovementType()).isEqualTo(InventoryMovementType.RESERVATION_EXPIRED);
            assertThat(m.getQuantityDelta()).isZero();
            assertThat(m.getReservedDelta()).isEqualTo(-3);
            assertThat(m.getActorId()).isNull();
        });

        List<InventoryMovement> movements2 = inventoryMovementRepository.findByOrderOrderIdOrderByCreatedAtAsc(expiredLegacyOrder.getOrderId());
        assertThat(movements2).anySatisfy(m -> {
            assertThat(m.getMovementType()).isEqualTo(InventoryMovementType.RESERVATION_EXPIRED);
            assertThat(m.getQuantityDelta()).isZero();
            assertThat(m.getReservedDelta()).isEqualTo(-2);
            assertThat(m.getActorId()).isNull();
        });

        // Idempotent second run produces zero changes
        OrderReservationService.CleanupResult secondRun = orderReservationService.cancelExpiredReservations();
        assertThat(secondRun.expiredOrdersCount()).isZero();
        assertThat(secondRun.releasedUnitsCount()).isZero();
        assertThat(secondRun.failedOrdersCount()).isZero();
    }

    @Test
    @DisplayName("Per-order fault isolation rolls back failing order without blocking subsequent expired orders")
    void cancelExpiredReservations_PartialFailureIsolation() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Product failingProduct = productRepository.save(Product.builder()
                .category(category)
                .nameAr("منتج فاشل")
                .nameEn("Failing Product")
                .sku("VAR-FAIL-" + suffix.toUpperCase())
                .price(new BigDecimal("500.00"))
                .costPrice(new BigDecimal("250.00"))
                .stockQuantity(10)
                .reservedQuantity(0)
                .isActive(true)
                .images(new ArrayList<>())
                .build());

        OffsetDateTime nowUtc = OffsetDateTime.now(ZoneOffset.UTC);

        // Older expired order on failingProduct (qty = 3)
        Order failingOrder = createPendingOrder(failingProduct, 3, "1001");
        failingOrder.setConfirmationDeadline(nowUtc.minusHours(4));
        orderRepository.save(failingOrder);

        // Newer expired order on primaryProduct (qty = 4)
        Order healthyOrder = createPendingOrder(primaryProduct, 4, "1002");
        healthyOrder.setConfirmationDeadline(nowUtc.minusHours(1));
        orderRepository.save(healthyOrder);

        ProductRepository spyProductRepository = mock(
                ProductRepository.class,
                AdditionalAnswers.delegatesTo(productRepository)
        );
        doThrow(new RuntimeException("Simulated lock failure"))
                .when(spyProductRepository)
                .findByIdForUpdate(failingProduct.getProductId());

        OrderReservationService isolatedService = new OrderReservationService(
                orderRepository,
                spyProductRepository,
                inventoryMovementRepository,
                transactionManager,
                dataSource,
                meterRegistryProvider
        );

        OrderReservationService.CleanupResult result = isolatedService.cancelExpiredReservations();

        assertThat(result.failedOrdersCount()).isEqualTo(1);
        assertThat(result.expiredOrdersCount()).isEqualTo(1);
        assertThat(result.releasedUnitsCount()).isEqualTo(4);

        // Failing order rolled back cleanly
        Order reloadedFailing = orderRepository.findById(failingOrder.getOrderId()).orElseThrow();
        Product reloadedFailingProduct = productRepository.findById(failingProduct.getProductId()).orElseThrow();
        assertThat(reloadedFailing.getOrderStatus()).isEqualTo(OrderStatus.PENDING_CUSTOMER_CONFIRMATION);
        assertThat(reloadedFailingProduct.getReservedQuantity()).isEqualTo(3);
        assertThat(inventoryMovementRepository.findByOrderOrderIdOrderByCreatedAtAsc(failingOrder.getOrderId()))
                .noneMatch(m -> m.getMovementType() == InventoryMovementType.RESERVATION_EXPIRED);

        // Healthy order expired and released
        Order reloadedHealthy = orderRepository.findById(healthyOrder.getOrderId()).orElseThrow();
        Product reloadedPrimaryProduct = productRepository.findById(primaryProduct.getProductId()).orElseThrow();
        assertThat(reloadedHealthy.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        assertThat(reloadedPrimaryProduct.getReservedQuantity()).isZero();
        assertThat(reloadedPrimaryProduct.getStockQuantity()).isEqualTo(20);
        assertThat(inventoryMovementRepository.findByOrderOrderIdOrderByCreatedAtAsc(healthyOrder.getOrderId()))
                .anyMatch(m -> m.getMovementType() == InventoryMovementType.RESERVATION_EXPIRED
                        && m.getReservedDelta() == -4
                        && m.getQuantityDelta() == 0);
    }
}
