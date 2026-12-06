package com.varellion.store.order.service;

import com.varellion.store.admin.catalog.dto.StockAdjustmentRequest;
import com.varellion.store.admin.catalog.service.AdminProductService;
import com.varellion.store.admin.order.dto.CreateReturnReceiptRequest;
import com.varellion.store.admin.order.dto.ReturnReceiptDto;
import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.CategoryRepository;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.common.exception.BusinessException;
import com.varellion.store.customer.repository.CustomerRepository;
import com.varellion.store.order.dto.CreateOrderRequest;
import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import com.varellion.store.order.repository.ReturnReceiptRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(locations = "classpath:application-test.properties")
class ReturnReceiptConcurrencyTest {

    @Autowired
    private ReturnReceiptService returnReceiptService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private AdminProductService adminProductService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ReturnReceiptRepository returnReceiptRepository;

    @Autowired
    private InventoryMovementRepository inventoryMovementRepository;

    @Autowired
    private CustomerRepository customerRepository;

    private Product product;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Category category = categoryRepository.save(Category.builder()
                .nameAr("محافظ")
                .nameEn("Wallets")
                .slug("wallets-" + suffix)
                .isActive(true)
                .build());

        product = productRepository.save(Product.builder()
                .category(category)
                .nameAr("محفظة جلد")
                .nameEn("Leather Wallet")
                .sku("VAR-CONC-" + suffix.toUpperCase())
                .price(new BigDecimal("800.00"))
                .costPrice(new BigDecimal("400.00"))
                .stockQuantity(10)
                .reservedQuantity(0)
                .isActive(true)
                .images(new ArrayList<>())
                .build());
    }

    @AfterEach
    void tearDown() {
        inventoryMovementRepository.deleteAll();
        returnReceiptRepository.deleteAll();
        orderRepository.deleteAll();
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        customerRepository.deleteAll();
    }

    private OrderResponseDto createShippedReturnedOrder(int qty) {
        OrderResponseDto created = orderService.createOrder(null, CreateOrderRequest.builder()
                .customerName("عميل متزامن")
                .customerPhone("01012345678")
                .shippingGovernorate("القاهرة")
                .shippingCityArea("المعادي")
                .shippingDetailedAddress("شارع 9")
                .items(List.of(new CreateOrderRequest.CreateOrderItemRequest(product.getProductId(), qty)))
                .build());
        orderService.updateOrderStatus(created.getOrderNumber(), OrderStatus.CONFIRMED, "Confirmed", null);
        orderService.updateOrderStatus(created.getOrderNumber(), OrderStatus.SHIPPED, "Shipped", null);
        return orderService.updateOrderStatus(created.getOrderNumber(), OrderStatus.RETURNED, "Returned", null);
    }

    @Test
    @DisplayName("5 concurrent return receipts with different idempotency keys on 1-unit order allow exactly 1 winner")
    void concurrentReturnReceipts_DifferentIdempotencyKeys_AllowExactlyOneWinner() throws Exception {
        OrderResponseDto order = createShippedReturnedOrder(1);
        UUID orderItemId = order.getItems().get(0).getOrderItemId();
        // Stock after shipping is 9

        int threads = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final String key = "conc-diff-key-" + i;
                futures.add(executor.submit(() -> {
                    readyLatch.countDown();
                    startLatch.await(5, TimeUnit.SECONDS);
                    try {
                        returnReceiptService.restockOrderItems(
                                order.getOrderNumber(),
                                key,
                                CreateReturnReceiptRequest.builder()
                                        .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                                                .orderItemId(orderItemId)
                                                .acceptedSellableQty(1)
                                                .damagedQty(0)
                                                .build()))
                                        .build(),
                                null
                        );
                        successCount.incrementAndGet();
                    } catch (BusinessException ex) {
                        rejectedCount.incrementAndGet();
                    }
                    return null;
                }));
            }

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();
            for (Future<?> f : futures) {
                f.get(15, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(4);

        Product finalProduct = productRepository.findById(product.getProductId()).orElseThrow();
        assertThat(finalProduct.getStockQuantity()).isEqualTo(10); // 9 + 1
        assertThat(returnReceiptRepository.findByOrderOrderIdOrderByCreatedAtAsc(order.getOrderId())).hasSize(1);
    }

    @Test
    @DisplayName("5 concurrent return receipts with same idempotency key never double-restock and return identical receiptId")
    void concurrentReturnReceipts_SameIdempotencyKey_NoDoubleRestock() throws Exception {
        OrderResponseDto order = createShippedReturnedOrder(1);
        UUID orderItemId = order.getItems().get(0).getOrderItemId();

        int threads = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        Set<UUID> receiptIds = java.util.Collections.synchronizedSet(new HashSet<>());
        AtomicInteger createdCount = new AtomicInteger(0);
        AtomicInteger replayCount = new AtomicInteger(0);

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    readyLatch.countDown();
                    startLatch.await(5, TimeUnit.SECONDS);
                    ReturnReceiptDto dto = returnReceiptService.restockOrderItems(
                            order.getOrderNumber(),
                            "shared-idem-key-1",
                            CreateReturnReceiptRequest.builder()
                                    .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                                            .orderItemId(orderItemId)
                                            .acceptedSellableQty(1)
                                            .damagedQty(0)
                                            .build()))
                                    .build(),
                            null
                    );
                    receiptIds.add(dto.getReceiptId());
                    if (dto.isIdempotentReplay()) {
                        replayCount.incrementAndGet();
                    } else {
                        createdCount.incrementAndGet();
                    }
                    return null;
                }));
            }

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();
            for (Future<?> f : futures) {
                f.get(15, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(receiptIds).hasSize(1);
        assertThat(createdCount.get()).isEqualTo(1);
        assertThat(replayCount.get()).isEqualTo(4);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStockQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("Concurrent warehouse restock and admin stock adjustment serialize without lost updates")
    void concurrentRestockAndAdminStockAdjustment_NoLostUpdates() throws Exception {
        OrderResponseDto order = createShippedReturnedOrder(2);
        UUID orderItemId = order.getItems().get(0).getOrderItemId();
        Product beforeRace = productRepository.findById(product.getProductId()).orElseThrow();
        int initialStockAfterShip = beforeRace.getStockQuantity(); // 8
        long expectedVersion = beforeRace.getVersion(); // 2

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger adminSuccess = new AtomicInteger(0);
        AtomicInteger adminConflict = new AtomicInteger(0);

        try {
            Future<ReturnReceiptDto> restockFuture = executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await(5, TimeUnit.SECONDS);
                return returnReceiptService.restockOrderItems(
                        order.getOrderNumber(),
                        "race-restock-key",
                        CreateReturnReceiptRequest.builder()
                                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                                        .orderItemId(orderItemId)
                                        .acceptedSellableQty(2)
                                        .damagedQty(0)
                                        .build()))
                                .build(),
                        null
                );
            });

            Future<?> adminFuture = executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await(5, TimeUnit.SECONDS);
                try {
                    adminProductService.adjustProductStock(
                            product.getProductId(),
                            StockAdjustmentRequest.builder()
                                    .delta(5)
                                    .expectedVersion(expectedVersion)
                                    .reason("توريد متزامن")
                                    .build()
                    );
                    adminSuccess.incrementAndGet();
                } catch (ObjectOptimisticLockingFailureException ex) {
                    adminConflict.incrementAndGet();
                }
                return null;
            });

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            ReturnReceiptDto receipt = restockFuture.get(15, TimeUnit.SECONDS);
            adminFuture.get(15, TimeUnit.SECONDS);
            assertThat(receipt.getReceiptId()).isNotNull();
        } finally {
            executor.shutdownNow();
        }

        Product finalProduct = productRepository.findById(product.getProductId()).orElseThrow();
        if (adminSuccess.get() == 1) {
            // Admin won lock first (8 + 5 = 13), then restock locked and added 2 (13 + 2 = 15)
            assertThat(adminConflict.get()).isZero();
            assertThat(finalProduct.getStockQuantity()).isEqualTo(initialStockAfterShip + 5 + 2);
        } else {
            // Restock won lock first (8 + 2 = 10, version bumped), admin safely rejected with 409 optimistic lock
            assertThat(adminConflict.get()).isEqualTo(1);
            assertThat(finalProduct.getStockQuantity()).isEqualTo(initialStockAfterShip + 2);
        }
    }
}
