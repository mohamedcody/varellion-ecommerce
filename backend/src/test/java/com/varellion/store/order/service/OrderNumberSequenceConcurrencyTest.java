package com.varellion.store.order.service;

import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.CategoryRepository;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.customer.repository.CustomerRepository;
import com.varellion.store.order.dto.CreateOrderRequest;
import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(locations = "classpath:application-test.properties")
class OrderNumberSequenceConcurrencyTest {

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

    @AfterEach
    void tearDown() {
        inventoryMovementRepository.deleteAll();
        orderRepository.deleteAll();
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        customerRepository.deleteAll();
    }

    @Test
    @DisplayName("DB-04: 30 concurrent order placements generate collision-free strictly sequential order numbers")
    void concurrentOrderPlacements_GenerateDistinctSequentialOrderNumbers() throws Exception {
        int threadCount = 30;

        Category category = categoryRepository.save(Category.builder()
                .nameAr("إكسسوارات متزامنة")
                .nameEn("Concurrent Accessories")
                .slug("concurrent-acc-" + UUID.randomUUID())
                .isActive(true)
                .build());

        List<Product> products = new ArrayList<>(threadCount);
        for (int i = 0; i < threadCount; i++) {
            products.add(productRepository.save(Product.builder()
                    .category(category)
                    .nameAr("منتج تسلسل " + i)
                    .nameEn("Sequence Product " + i)
                    .sku("VAR-SEQ-" + i + "-" + UUID.randomUUID().toString().substring(0, 8))
                    .price(new BigDecimal("500.00"))
                    .costPrice(new BigDecimal("250.00"))
                    .stockQuantity(50)
                    .reservedQuantity(0)
                    .isActive(true)
                    .build()));
        }

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<OrderResponseDto>> futures = new ArrayList<>(threadCount);

        for (int i = 0; i < threadCount; i++) {
            final int index = i;
            final UUID productId = products.get(i).getProductId();
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await();

                CreateOrderRequest request = CreateOrderRequest.builder()
                        .customerName("عميل متزامن " + index)
                        .customerPhone(String.format("010%08d", 10000000 + index))
                        .shippingGovernorate("القاهرة")
                        .shippingCityArea("المعادي")
                        .shippingDetailedAddress("شارع 9، مبنى " + index)
                        .paymentMethod("CASH_ON_DELIVERY")
                        .items(List.of(new CreateOrderRequest.CreateOrderItemRequest(productId, 1)))
                        .build();

                return orderService.createOrder(null, request);
            }));
        }

        boolean allReady = readyLatch.await(10, TimeUnit.SECONDS);
        assertThat(allReady).isTrue();

        startLatch.countDown();

        List<OrderResponseDto> results = new ArrayList<>(threadCount);
        try {
            for (Future<OrderResponseDto> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdown();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }

        assertThat(results).hasSize(threadCount);

        Set<String> uniqueOrderNumbers = new HashSet<>();
        List<Long> sequenceSuffixes = new ArrayList<>(threadCount);

        for (OrderResponseDto dto : results) {
            assertThat(dto.getOrderId()).isNotNull();
            assertThat(dto.getOrderNumber()).matches("^VAR-\\d{8}-\\d{4,}$");
            uniqueOrderNumbers.add(dto.getOrderNumber());

            String suffix = dto.getOrderNumber().substring(dto.getOrderNumber().lastIndexOf('-') + 1);
            sequenceSuffixes.add(Long.parseLong(suffix));
            assertThat(orderRepository.findByOrderNumberIgnoreCase(dto.getOrderNumber())).isPresent();
        }

        assertThat(uniqueOrderNumbers).hasSize(threadCount);

        Collections.sort(sequenceSuffixes);
        assertThat(sequenceSuffixes.get(0)).isGreaterThanOrEqualTo(1000L);
        for (int i = 1; i < sequenceSuffixes.size(); i++) {
            assertThat(sequenceSuffixes.get(i)).isEqualTo(sequenceSuffixes.get(i - 1) + 1L);
        }
    }
}
