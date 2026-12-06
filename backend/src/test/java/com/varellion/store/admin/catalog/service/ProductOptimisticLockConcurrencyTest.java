package com.varellion.store.admin.catalog.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.varellion.store.admin.catalog.dto.AdminProductDto;
import com.varellion.store.admin.catalog.dto.StockAdjustmentRequest;
import com.varellion.store.admin.catalog.dto.UpdateProductRequest;
import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.CategoryRepository;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.customer.repository.CustomerRepository;
import com.varellion.store.order.dto.CreateOrderRequest;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import com.varellion.store.order.service.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-test.properties")
class ProductOptimisticLockConcurrencyTest {

    @Autowired
    private AdminProductService adminProductService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private InventoryMovementRepository inventoryMovementRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID categoryId;
    private UUID productId;
    private String productSku;

    @BeforeEach
    void setUp() {
        String uniqueSuffix = UUID.randomUUID().toString().substring(0, 8);
        Category category = categoryRepository.save(Category.builder()
                .nameAr("ساعات فاخرة")
                .nameEn("Luxury Watches")
                .slug("watches-" + uniqueSuffix)
                .isActive(true)
                .build());
        categoryId = category.getCategoryId();

        productSku = "VAR-LOCK-" + uniqueSuffix.toUpperCase();
        Product product = productRepository.save(Product.builder()
                .category(category)
                .nameAr("ساعة ذهبية كلاسيكية")
                .nameEn("Classic Gold Watch")
                .descriptionAr("وصف تجريبي")
                .descriptionEn("Test description")
                .sku(productSku)
                .price(new BigDecimal("3000.00"))
                .costPrice(new BigDecimal("1500.00"))
                .stockQuantity(10)
                .reservedQuantity(0)
                .isActive(true)
                .images(new ArrayList<>())
                .build());
        productId = product.getProductId();
    }

    @AfterEach
    void tearDown() {
        inventoryMovementRepository.deleteAll();
        orderRepository.deleteAll();
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        customerRepository.deleteAll();
    }

    private CreateOrderRequest buildCheckoutRequest(int quantity) {
        return CreateOrderRequest.builder()
                .customerName("أحمد محمود")
                .customerPhone("01012345678")
                .shippingGovernorate("القاهرة")
                .shippingCityArea("المعادي")
                .shippingDetailedAddress("شارع 9 مبنى 15")
                .items(List.of(CreateOrderRequest.CreateOrderItemRequest.builder()
                        .productId(productId)
                        .quantity(quantity)
                        .build()))
                .build();
    }

    @Test
    @DisplayName("Stale updateProduct fails with 409 Conflict after checkout increments version and preserves reservedQuantity")
    @WithMockUser(username = "admin@varellion.com", roles = {"ADMIN"})
    void staleUpdateProduct_AfterCheckout_ThrowsOptimisticLockAndReturns409() throws Exception {
        AdminProductDto initialSnapshot = adminProductService.getAdminProductById(productId);
        assertThat(initialSnapshot.getVersion()).isEqualTo(0L);
        assertThat(initialSnapshot.getReservedQuantity()).isZero();

        // Customer checkout reserves 3 units and increments Product.version to 1
        orderService.createOrder(null, buildCheckoutRequest(3));

        Product afterCheckout = productRepository.findById(productId).orElseThrow();
        assertThat(afterCheckout.getReservedQuantity()).isEqualTo(3);
        assertThat(afterCheckout.getVersion()).isEqualTo(1L);

        // Stale admin update using version=0 must fail at service layer
        UpdateProductRequest staleRequest = UpdateProductRequest.builder()
                .categoryId(categoryId)
                .nameAr("ساعة معدلة متأخرة")
                .nameEn("Stale Updated Watch")
                .sku(productSku)
                .price(new BigDecimal("3200.00"))
                .costPrice(new BigDecimal("1600.00"))
                .stockQuantity(20)
                .isActive(true)
                .version(initialSnapshot.getVersion())
                .build();

        assertThatThrownBy(() -> adminProductService.updateProduct(productId, staleRequest))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        // Same stale request over HTTP returns 409 Conflict
        mockMvc.perform(put("/api/admin/products/{productId}", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(staleRequest)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("تم تعديل البيانات بواسطة مستخدم أو عملية أخرى، يرجى تحديث الصفحة والمحاولة مرة أخرى"));

        // Verify checkout reservation and original product values were not overwritten
        Product unchanged = productRepository.findById(productId).orElseThrow();
        assertThat(unchanged.getStockQuantity()).isEqualTo(10);
        assertThat(unchanged.getReservedQuantity()).isEqualTo(3);
        assertThat(unchanged.getPrice()).isEqualByComparingTo("3000.00");
        assertThat(unchanged.getVersion()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Stale adjustProductStock fails with 409 Conflict after checkout and succeeds with fresh version")
    @WithMockUser(username = "admin@varellion.com", roles = {"ADMIN"})
    void staleAdjustProductStock_AfterCheckout_ThrowsOptimisticLockAndPreservesCheckoutReservation() throws Exception {
        AdminProductDto initialSnapshot = adminProductService.getAdminProductById(productId);
        assertThat(initialSnapshot.getVersion()).isEqualTo(0L);

        // Customer checkout reserves 2 units and increments Product.version to 1
        orderService.createOrder(null, buildCheckoutRequest(2));

        Product afterCheckout = productRepository.findById(productId).orElseThrow();
        assertThat(afterCheckout.getReservedQuantity()).isEqualTo(2);
        assertThat(afterCheckout.getVersion()).isEqualTo(1L);

        StockAdjustmentRequest staleAdjustment = StockAdjustmentRequest.builder()
                .delta(5)
                .expectedVersion(initialSnapshot.getVersion())
                .reason("توريد مخزون جديد")
                .build();

        assertThatThrownBy(() -> adminProductService.adjustProductStock(productId, staleAdjustment))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        mockMvc.perform(patch("/api/admin/products/{productId}/stock", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(staleAdjustment)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("تم تعديل البيانات بواسطة مستخدم أو عملية أخرى، يرجى تحديث الصفحة والمحاولة مرة أخرى"));

        // Verify checkout deduction was not overwritten
        Product stillIntact = productRepository.findById(productId).orElseThrow();
        assertThat(stillIntact.getStockQuantity()).isEqualTo(10);
        assertThat(stillIntact.getReservedQuantity()).isEqualTo(2);
        assertThat(stillIntact.getVersion()).isEqualTo(1L);

        // Retrying with the fresh version succeeds and preserves reservedQuantity=2
        StockAdjustmentRequest freshAdjustment = StockAdjustmentRequest.builder()
                .delta(5)
                .expectedVersion(stillIntact.getVersion())
                .reason("توريد مخزون جديد بعد التحديث")
                .build();

        AdminProductDto updated = adminProductService.adjustProductStock(productId, freshAdjustment);
        assertThat(updated.getStockQuantity()).isEqualTo(15);
        assertThat(updated.getReservedQuantity()).isEqualTo(2);
        assertThat(updated.getAvailableStock()).isEqualTo(13);
        assertThat(updated.getVersion()).isEqualTo(2L);
    }

    @Test
    @DisplayName("Concurrent adjustProductStock requests with same expectedVersion allow only one winner")
    void concurrentAdjustProductStock_SameExpectedVersion_AllowsOnlyOneWinner() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                final int idx = i;
                futures.add(executor.submit(() -> {
                    readyLatch.countDown();
                    startLatch.await(5, TimeUnit.SECONDS);
                    try {
                        adminProductService.adjustProductStock(productId, StockAdjustmentRequest.builder()
                                .delta(4)
                                .expectedVersion(0L)
                                .reason("تعديل متزامن #" + idx)
                                .build());
                        successCount.incrementAndGet();
                    } catch (ObjectOptimisticLockingFailureException ex) {
                        conflictCount.incrementAndGet();
                    }
                    return null;
                }));
            }

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(1);

        Product finalProduct = productRepository.findById(productId).orElseThrow();
        assertThat(finalProduct.getStockQuantity()).isEqualTo(14);
        assertThat(finalProduct.getVersion()).isEqualTo(1L);
    }
}
