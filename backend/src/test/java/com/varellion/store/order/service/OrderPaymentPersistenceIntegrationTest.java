package com.varellion.store.order.service;

import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.CategoryRepository;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.common.exception.BusinessException;
import com.varellion.store.customer.entity.Customer;
import com.varellion.store.customer.repository.CustomerRepository;
import com.varellion.store.order.dto.ConvertToCodRequest;
import com.varellion.store.order.dto.CreateOrderRequest;
import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.entity.PaymentMethod;
import com.varellion.store.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
class OrderPaymentPersistenceIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private CustomerRepository customerRepository;

    private Product testProduct;
    private Customer testCustomer;

    @BeforeEach
    void setUp() {
        Category category = categoryRepository.save(Category.builder()
                .nameAr("ساعات")
                .nameEn("Watches")
                .slug("watches-" + UUID.randomUUID())
                .isActive(true)
                .build());

        testProduct = productRepository.save(Product.builder()
                .category(category)
                .nameAr("ساعة فاريليون أصلية")
                .nameEn("Varellion Original Watch")
                .sku("VAR-TST-" + UUID.randomUUID().toString().substring(0, 8))
                .price(new BigDecimal("1500.00"))
                .costPrice(new BigDecimal("800.00"))
                .stockQuantity(25)
                .reservedQuantity(0)
                .isActive(true)
                .build());

        testCustomer = customerRepository.save(Customer.builder()
                .userId(UUID.randomUUID())
                .fullName("عميل تكامل")
                .phoneNumber("01012345678")
                .isActive(true)
                .build());
    }

    private CreateOrderRequest buildRequest(String paymentMethod) {
        return CreateOrderRequest.builder()
                .customerName("عميل تكامل")
                .customerPhone("01012345678")
                .shippingGovernorate("القاهرة")
                .shippingCityArea("المعادي")
                .shippingDetailedAddress("شارع 9")
                .paymentMethod(paymentMethod)
                .items(List.of(new CreateOrderRequest.CreateOrderItemRequest(testProduct.getProductId(), 1)))
                .build();
    }

    @Test
    @DisplayName("ORD-02: Persists CARD, INSTAPAY, VODAFONE_CASH, and CASH_ON_DELIVERY on orders without touching adminNotes")
    void createOrder_PersistsPaymentMethodEnumAndLeavesAdminNotesNull() {
        for (String method : List.of("CARD", "INSTAPAY", "VODAFONE_CASH", "CASH_ON_DELIVERY")) {
            OrderResponseDto created = orderService.createOrder(null, buildRequest(method));
            Order persisted = orderRepository.findByOrderNumberIgnoreCase(created.getOrderNumber()).orElseThrow();

            assertThat(persisted.getPaymentMethod()).isEqualTo(PaymentMethod.valueOf(method));
            assertThat(persisted.getAdminNotes()).isNull();
            assertThat(created.getPaymentMethod()).isEqualTo(method);

            OrderResponseDto tracked = orderService.trackOrder(created.getOrderNumber(), "01012345678");
            assertThat(tracked.getPaymentMethod()).isEqualTo(method);
        }
    }

    @Test
    @DisplayName("ORD-02: Defaults null/blank paymentMethod to CASH_ON_DELIVERY and rejects UNKNOWN or ONLINE_CARD")
    void createOrder_NullDefaultsToCodAndRejectsUnknownOrLegacyCardName() {
        OrderResponseDto defaultCreated = orderService.createOrder(null, buildRequest(null));
        Order persisted = orderRepository.findByOrderNumberIgnoreCase(defaultCreated.getOrderNumber()).orElseThrow();
        assertThat(persisted.getPaymentMethod()).isEqualTo(PaymentMethod.CASH_ON_DELIVERY);

        int reservedBeforeInvalid = productRepository.findById(testProduct.getProductId())
                .orElseThrow().getReservedQuantity();

        for (String invalid : List.of("UNKNOWN", "ONLINE_CARD", "INVALID_METHOD")) {
            assertThatThrownBy(() -> orderService.createOrder(null, buildRequest(invalid)))
                    .isInstanceOf(BusinessException.class);
        }

        int reservedAfterInvalid = productRepository.findById(testProduct.getProductId())
                .orElseThrow().getReservedQuantity();
        assertThat(reservedAfterInvalid).isEqualTo(reservedBeforeInvalid);
    }

    @Test
    @DisplayName("ORD-02: Historical UNKNOWN order preserves UNKNOWN in DTOs instead of fabricating COD")
    void historicalUnknownOrder_ReturnsUnknownAcrossTrackingAndAdminEndpoints() {
        Order legacyOrder = orderRepository.save(Order.builder()
                .orderNumber("VAR-LEGACY-0001")
                .customer(testCustomer)
                .customerName("عميل قديم")
                .customerPhone("01012345678")
                .shippingGovernorate("القاهرة")
                .shippingCityArea("مدينة نصر")
                .shippingDetailedAddress("شارع عباس العقاد")
                .currency("EGP")
                .subtotal(new BigDecimal("1500.00"))
                .discountTotal(BigDecimal.ZERO)
                .shippingFee(new BigDecimal("50.00"))
                .totalAmount(new BigDecimal("1550.00"))
                .paymentMethod(PaymentMethod.UNKNOWN)
                .orderStatus(OrderStatus.DELIVERED)
                .shippedAt(OffsetDateTime.now().minusDays(1))
                .build());

        OrderResponseDto tracked = orderService.trackOrder(legacyOrder.getOrderNumber(), "01012345678");
        OrderResponseDto admin = orderService.getAdminOrderByNumber(legacyOrder.getOrderNumber());

        assertThat(tracked.getPaymentMethod()).isEqualTo("UNKNOWN");
        assertThat(admin.getPaymentMethod()).isEqualTo("UNKNOWN");
    }

    @Test
    @DisplayName("ORD-02 & INV-01: updateOrderStatus persists shippedAt on SHIPPED and preserves it on DELIVERED")
    void updateOrderStatus_PersistsAndPreservesShippedAt() {
        OrderResponseDto created = orderService.createOrder(null, buildRequest("CARD"));
        orderService.updateOrderStatus(created.getOrderNumber(), OrderStatus.CONFIRMED, "Confirmed");
        orderService.updateOrderStatus(created.getOrderNumber(), OrderStatus.SHIPPED, "Shipped");

        Order afterShip = orderRepository.findByOrderNumberIgnoreCase(created.getOrderNumber()).orElseThrow();
        assertThat(afterShip.getShippedAt()).isNotNull();
        OffsetDateTime recordedShippedAt = afterShip.getShippedAt();

        orderService.updateOrderStatus(created.getOrderNumber(), OrderStatus.DELIVERED, "Delivered");
        Order afterDelivery = orderRepository.findByOrderNumberIgnoreCase(created.getOrderNumber()).orElseThrow();
        assertThat(afterDelivery.getShippedAt()).isEqualTo(recordedShippedAt);
    }

    @Test
    @DisplayName("ORD-02: convertToCashOnDelivery persists CASH_ON_DELIVERY on CARD order and is idempotent")
    void convertToCashOnDelivery_PersistsAndIsIdempotent() {
        OrderResponseDto created = orderService.createOrder(null, buildRequest("CARD"));

        ConvertToCodRequest codReq = ConvertToCodRequest.builder()
                .orderNumber(created.getOrderNumber())
                .phone("01012345678")
                .build();

        OrderResponseDto converted = orderService.convertToCashOnDelivery(null, codReq);
        assertThat(converted.getPaymentMethod()).isEqualTo("CASH_ON_DELIVERY");

        Order persisted = orderRepository.findByOrderNumberIgnoreCase(created.getOrderNumber()).orElseThrow();
        assertThat(persisted.getPaymentMethod()).isEqualTo(PaymentMethod.CASH_ON_DELIVERY);
        int historyCount = persisted.getStatusHistory().size();

        OrderResponseDto secondCall = orderService.convertToCashOnDelivery(null, codReq);
        assertThat(secondCall.getPaymentMethod()).isEqualTo("CASH_ON_DELIVERY");
        assertThat(orderRepository.findByOrderNumberIgnoreCase(created.getOrderNumber())
                .orElseThrow().getStatusHistory()).hasSize(historyCount);
    }
}
