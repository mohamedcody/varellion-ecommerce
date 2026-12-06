package com.varellion.store.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.varellion.store.admin.order.dto.CreateReturnReceiptRequest;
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
import com.varellion.store.order.repository.ReturnReceiptRepository;
import com.varellion.store.security.service.CustomUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-test.properties")
class ReturnReceiptIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrderService orderService;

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
                .nameAr("ساعات")
                .nameEn("Watches")
                .slug("watches-" + suffix)
                .isActive(true)
                .build());

        product = productRepository.save(Product.builder()
                .category(category)
                .nameAr("ساعة زمردية")
                .nameEn("Emerald Watch")
                .sku("VAR-RET-" + suffix.toUpperCase())
                .price(new BigDecimal("2000.00"))
                .costPrice(new BigDecimal("1000.00"))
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

    private OrderResponseDto createAndShipOrder(int qty) {
        OrderResponseDto created = orderService.createOrder(null, CreateOrderRequest.builder()
                .customerName("محمد علي")
                .customerPhone("01012345678")
                .shippingGovernorate("القاهرة")
                .shippingCityArea("المعادي")
                .shippingDetailedAddress("شارع 9")
                .paymentMethod("CASH_ON_DELIVERY")
                .items(List.of(new CreateOrderRequest.CreateOrderItemRequest(product.getProductId(), qty)))
                .build());

        orderService.updateOrderStatus(created.getOrderNumber(), OrderStatus.CONFIRMED, "Confirmed", null);
        return orderService.updateOrderStatus(created.getOrderNumber(), OrderStatus.SHIPPED, "Shipped", null);
    }

    @Test
    @DisplayName("Full lifecycle: restocks sellable units, logs damaged & movement ledger, enforces idempotency and over-return guards")
    void fullReturnReceiptLifecycle_RestocksLogsMovementsAndEnforcesIdempotency() throws Exception {
        OrderResponseDto shipped = createAndShipOrder(3);
        String orderNumber = shipped.getOrderNumber();
        UUID orderItemId = shipped.getItems().get(0).getOrderItemId();

        // After shipment: stock=7, reserved=0
        Product afterShip = productRepository.findById(product.getProductId()).orElseThrow();
        assertThat(afterShip.getStockQuantity()).isEqualTo(7);
        assertThat(afterShip.getReservedQuantity()).isZero();
        assertThat(afterShip.getVersion()).isEqualTo(2L); // +1 createOrder, +1 ship

        orderService.updateOrderStatus(orderNumber, OrderStatus.RETURNED, "Customer returned", null);

        // Status transition to RETURNED alone must NOT alter stock
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStockQuantity()).isEqualTo(7);

        CustomUserDetails adminPrincipal = new CustomUserDetails(
                null, "admin@varellion.com", "pw", true, true,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );

        CreateReturnReceiptRequest req = CreateReturnReceiptRequest.builder()
                .warehouseNotes("2 سليمة و1 تالفة")
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemId)
                        .acceptedSellableQty(2)
                        .damagedQty(1)
                        .conditionNotes("خدش في العلبة")
                        .build()))
                .build();

        // 1. First POST creates receipt -> 201 Created
        MvcResult firstResult = mockMvc.perform(post("/api/admin/orders/{orderNumber}/return-receipt", orderNumber)
                        .with(user(adminPrincipal))
                        .header("Idempotency-Key", "receipt-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.orderNumber").value(orderNumber))
                .andExpect(jsonPath("$.data.idempotentReplay").value(false))
                .andExpect(jsonPath("$.data.items[0].acceptedSellableQty").value(2))
                .andExpect(jsonPath("$.data.items[0].damagedQty").value(1))
                .andReturn();

        String receiptId = objectMapper.readTree(firstResult.getResponse().getContentAsString())
                .path("data").path("receiptId").asText();

        Product afterRestock = productRepository.findById(product.getProductId()).orElseThrow();
        assertThat(afterRestock.getStockQuantity()).isEqualTo(9); // 7 + 2
        assertThat(afterRestock.getVersion()).isEqualTo(3L);

        List<InventoryMovement> movements = inventoryMovementRepository.findByOrderOrderIdOrderByCreatedAtAsc(shipped.getOrderId());
        assertThat(movements).extracting(InventoryMovement::getMovementType)
                .containsExactly(
                        InventoryMovementType.RESERVATION_CREATED,
                        InventoryMovementType.SHIPMENT_DEDUCTED,
                        InventoryMovementType.RETURN_RESTOCKED,
                        InventoryMovementType.RETURN_DAMAGED
                );
        assertThat(movements.get(2).getQuantityDelta()).isEqualTo(2);
        assertThat(movements.get(2).getStockAfter()).isEqualTo(9);
        assertThat(movements.get(3).getQuantityDelta()).isZero();
        assertThat(movements.get(3).getStockAfter()).isEqualTo(9);

        // 2. Idempotent replay with same Idempotency-Key -> 200 OK without double-increment
        mockMvc.perform(post("/api/admin/orders/{orderNumber}/return-receipt", orderNumber)
                        .with(user(adminPrincipal))
                        .header("Idempotency-Key", "receipt-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.receiptId").value(receiptId))
                .andExpect(jsonPath("$.data.idempotentReplay").value(true));

        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStockQuantity()).isEqualTo(9);

        // 3. Cumulative over-return with new key -> 400 Bad Request
        CreateReturnReceiptRequest overReq = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(orderItemId)
                        .acceptedSellableQty(1)
                        .damagedQty(0)
                        .build()))
                .build();

        mockMvc.perform(post("/api/admin/orders/{orderNumber}/return-receipt", orderNumber)
                        .with(user(adminPrincipal))
                        .header("Idempotency-Key", "receipt-key-002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overReq)))
                .andExpect(status().isBadRequest());

        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStockQuantity()).isEqualTo(9);

        // 4. Reusing Idempotency-Key on a different returned order -> 409 Conflict
        OrderResponseDto secondShipped = createAndShipOrder(1);
        orderService.updateOrderStatus(secondShipped.getOrderNumber(), OrderStatus.RETURNED, "Returned 2", null);
        CreateReturnReceiptRequest secondReq = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(secondShipped.getItems().get(0).getOrderItemId())
                        .acceptedSellableQty(1)
                        .damagedQty(0)
                        .build()))
                .build();

        mockMvc.perform(post("/api/admin/orders/{orderNumber}/return-receipt", secondShipped.getOrderNumber())
                        .with(user(adminPrincipal))
                        .header("Idempotency-Key", "receipt-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secondReq)))
                .andExpect(status().isConflict());

        // 5. GET return-receipts returns the recorded receipt
        mockMvc.perform(get("/api/admin/orders/{orderNumber}/return-receipts", orderNumber)
                        .with(user(adminPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].receiptId").value(receiptId));
    }

    @Test
    @WithMockUser(username = "admin@varellion.com", roles = "ADMIN")
    @DisplayName("Rejects pre-shipment CANCELLED order and allows post-shipment CANCELLED order")
    void preShipmentCancelledRejected_PostShipmentCancelledAllowed() throws Exception {
        // Pre-shipment CANCELLED
        OrderResponseDto preCancelOrder = orderService.createOrder(null, CreateOrderRequest.builder()
                .customerName("سارة")
                .customerPhone("01012345678")
                .shippingGovernorate("القاهرة")
                .shippingCityArea("مدينة نصر")
                .shippingDetailedAddress("شارع عباس العقاد")
                .items(List.of(new CreateOrderRequest.CreateOrderItemRequest(product.getProductId(), 2)))
                .build());
        orderService.updateOrderStatus(preCancelOrder.getOrderNumber(), OrderStatus.CANCELLED, "Cancelled early", null);

        CreateReturnReceiptRequest preReq = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(preCancelOrder.getItems().get(0).getOrderItemId())
                        .acceptedSellableQty(2)
                        .damagedQty(0)
                        .build()))
                .build();

        mockMvc.perform(post("/api/admin/orders/{orderNumber}/return-receipt", preCancelOrder.getOrderNumber())
                        .header("Idempotency-Key", "pre-cancel-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(preReq)))
                .andExpect(status().isBadRequest());

        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStockQuantity()).isEqualTo(10);

        // Post-shipment CANCELLED
        OrderResponseDto postCancelOrder = createAndShipOrder(2);
        Order persisted = orderRepository.findByOrderNumberIgnoreCase(postCancelOrder.getOrderNumber()).orElseThrow();
        assertThat(persisted.getShippedAt()).isNotNull();
        orderService.updateOrderStatus(postCancelOrder.getOrderNumber(), OrderStatus.CANCELLED, "Cancelled in transit", null);

        CreateReturnReceiptRequest postReq = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(postCancelOrder.getItems().get(0).getOrderItemId())
                        .acceptedSellableQty(2)
                        .damagedQty(0)
                        .build()))
                .build();

        mockMvc.perform(post("/api/admin/orders/{orderNumber}/return-receipt", postCancelOrder.getOrderNumber())
                        .header("Idempotency-Key", "post-cancel-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(postReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.items[0].acceptedSellableQty").value(2));

        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStockQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("Enforces ROLE_ADMIN security (401/403) and header/path validation (400)")
    void securityAndValidationChecks() throws Exception {
        CreateReturnReceiptRequest req = CreateReturnReceiptRequest.builder()
                .items(List.of(CreateReturnReceiptRequest.ReturnReceiptItemRequest.builder()
                        .orderItemId(UUID.randomUUID())
                        .acceptedSellableQty(1)
                        .damagedQty(0)
                        .build()))
                .build();

        // Anonymous -> 401
        mockMvc.perform(post("/api/admin/orders/VAR-20261202-0001/return-receipt")
                        .header("Idempotency-Key", "sec-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());

        // ROLE_USER -> 403
        mockMvc.perform(post("/api/admin/orders/VAR-20261202-0001/return-receipt")
                        .with(user("customer@varellion.com").roles("USER"))
                        .header("Idempotency-Key", "sec-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        // Missing Idempotency-Key -> 400
        mockMvc.perform(post("/api/admin/orders/VAR-20261202-0001/return-receipt")
                        .with(user("admin@varellion.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

        // Invalid orderNumber pattern -> 400
        mockMvc.perform(post("/api/admin/orders/BAD-FORMAT/return-receipt")
                        .with(user("admin@varellion.com").roles("ADMIN"))
                        .header("Idempotency-Key", "sec-3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }
}
