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
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(locations = "classpath:application-test.properties")
class ExpiredReservationConcurrencyTest {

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

    private Product product;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Category category = categoryRepository.save(Category.builder()
                .nameAr("ساعات متزامنة")
                .nameEn("Concurrent Watches")
                .slug("conc-watches-" + suffix)
                .isActive(true)
                .build());

        product = productRepository.save(Product.builder()
                .category(category)
                .nameAr("ساعة كرونوغراف")
                .nameEn("Chronograph Watch")
                .sku("VAR-CONC-EXP-" + suffix.toUpperCase())
                .price(new BigDecimal("1800.00"))
                .costPrice(new BigDecimal("900.00"))
                .stockQuantity(50)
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

    @Test
    @DisplayName("Concurrent workers expire each order once and release reservedQuantity exactly once")
    void concurrentCleanupWorkers_ExpireEachOrderOnce() throws Exception {
        int orderCount = 6;
        int qtyPerOrder = 2;
        OffsetDateTime baseDeadline = OffsetDateTime.now(ZoneOffset.UTC).minusHours(10);
        List<UUID> orderIds = new ArrayList<>();

        for (int i = 0; i < orderCount; i++) {
            OrderResponseDto created = orderService.createOrder(null, CreateOrderRequest.builder()
                    .customerName("عميل متزامن " + i)
                    .customerPhone("0101234560" + i)
                    .shippingGovernorate("القاهرة")
                    .shippingCityArea("المعادي")
                    .shippingDetailedAddress("شارع 9")
                    .items(List.of(new CreateOrderRequest.CreateOrderItemRequest(product.getProductId(), qtyPerOrder)))
                    .build());

            Order order = orderRepository.findByOrderNumberIgnoreCase(created.getOrderNumber()).orElseThrow();
            order.setConfirmationDeadline(baseDeadline.plusMinutes(i));
            orderRepository.save(order);
            orderIds.add(order.getOrderId());
        }

        Product preCleanup = productRepository.findById(product.getProductId()).orElseThrow();
        assertThat(preCleanup.getReservedQuantity()).isEqualTo(orderCount * qtyPerOrder);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        Future<OrderReservationService.CleanupResult> worker1 = executor.submit(() -> {
            readyLatch.countDown();
            startLatch.await();
            return orderReservationService.cancelExpiredReservations();
        });

        Future<OrderReservationService.CleanupResult> worker2 = executor.submit(() -> {
            readyLatch.countDown();
            startLatch.await();
            return orderReservationService.cancelExpiredReservations();
        });

        assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
        startLatch.countDown();

        OrderReservationService.CleanupResult result1 = worker1.get(15, TimeUnit.SECONDS);
        OrderReservationService.CleanupResult result2 = worker2.get(15, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(result1.failedOrdersCount()).isZero();
        assertThat(result2.failedOrdersCount()).isZero();
        assertThat(result1.expiredOrdersCount() + result2.expiredOrdersCount()).isEqualTo(orderCount);
        assertThat(result1.releasedUnitsCount() + result2.releasedUnitsCount()).isEqualTo(orderCount * qtyPerOrder);

        Product postCleanup = productRepository.findById(product.getProductId()).orElseThrow();
        assertThat(postCleanup.getStockQuantity()).isEqualTo(50);
        assertThat(postCleanup.getReservedQuantity()).isZero();

        for (UUID orderId : orderIds) {
            Order order = orderRepository.findById(orderId).orElseThrow();
            assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);

            List<InventoryMovement> expiredMovements = inventoryMovementRepository
                    .findByOrderOrderIdOrderByCreatedAtAsc(orderId)
                    .stream()
                    .filter(m -> m.getMovementType() == InventoryMovementType.RESERVATION_EXPIRED)
                    .toList();
            assertThat(expiredMovements).hasSize(1);
            assertThat(expiredMovements.get(0).getReservedDelta()).isEqualTo(-qtyPerOrder);
            assertThat(expiredMovements.get(0).getQuantityDelta()).isZero();
        }
    }
}
