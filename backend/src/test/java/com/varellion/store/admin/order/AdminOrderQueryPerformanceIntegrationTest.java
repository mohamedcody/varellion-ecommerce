package com.varellion.store.admin.order;

import com.varellion.store.admin.order.dto.PagedOrdersResponse;
import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.entity.ProductImage;
import com.varellion.store.catalog.repository.CategoryRepository;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.customer.entity.Customer;
import com.varellion.store.customer.repository.CustomerRepository;
import com.varellion.store.order.dto.OrderItemDto;
import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderItem;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.entity.OrderStatusHistory;
import com.varellion.store.order.entity.PaymentMethod;
import com.varellion.store.order.entity.ShippingFeeStatus;
import com.varellion.store.order.repository.OrderRepository;
import com.varellion.store.order.service.OrderService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
class AdminOrderQueryPerformanceIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private OrderRepository orderRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    @DisplayName("PERF-01: getAdminOrders populates items, product images, and statusHistory within <= 8 SQL statements for 12+ orders")
    void getAdminOrders_HydratesItemsImagesAndHistoryWithoutNPlusOneCascade() {
        int orderCount = 12;
        int itemsPerOrder = 3;

        Category category = categoryRepository.save(Category.builder()
                .nameAr("ساعات وإكسسوارات")
                .nameEn("Watches & Accessories")
                .slug("perf-watches-" + UUID.randomUUID())
                .isActive(true)
                .build());

        Customer customer = customerRepository.save(Customer.builder()
                .userId(UUID.randomUUID())
                .fullName("عميل اختبار الأداء")
                .phoneNumber("01012345678")
                .isActive(true)
                .build());

        for (int oIdx = 0; oIdx < orderCount; oIdx++) {
            Order order = Order.builder()
                    .orderNumber(String.format("VAR-20261203-%04d", 8000 + oIdx))
                    .customer(customer)
                    .customerName("عميل اختبار الأداء " + oIdx)
                    .customerPhone("01012345678")
                    .shippingGovernorate("القاهرة")
                    .shippingCityArea("المعادي")
                    .shippingDetailedAddress("شارع 9، برج " + oIdx)
                    .currency("EGP")
                    .subtotal(new BigDecimal("1500.00"))
                    .discountTotal(BigDecimal.ZERO)
                    .shippingFee(new BigDecimal("50.00"))
                    .totalAmount(new BigDecimal("1550.00"))
                    .paymentMethod(PaymentMethod.CASH_ON_DELIVERY)
                    .orderStatus(OrderStatus.CONFIRMED)
                    .shippingFeeStatus(ShippingFeeStatus.PENDING)
                    .items(new ArrayList<>())
                    .statusHistory(new ArrayList<>())
                    .build();

            for (int iIdx = 0; iIdx < itemsPerOrder; iIdx++) {
                String uniqueTag = oIdx + "-" + iIdx + "-" + UUID.randomUUID().toString().substring(0, 6);
                Product product = Product.builder()
                        .category(category)
                        .nameAr("منتج أداء " + uniqueTag)
                        .nameEn("Perf Product " + uniqueTag)
                        .sku("VAR-PERF-" + uniqueTag.toUpperCase())
                        .price(new BigDecimal("500.00"))
                        .costPrice(new BigDecimal("250.00"))
                        .stockQuantity(100)
                        .reservedQuantity(1)
                        .isActive(true)
                        .images(new ArrayList<>())
                        .build();

                ProductImage mainImage = ProductImage.builder()
                        .product(product)
                        .imageUrl("https://varellion.com/images/perf-" + uniqueTag + ".jpg")
                        .isMain(true)
                        .displayOrder(0)
                        .build();
                product.getImages().add(mainImage);

                product = productRepository.save(product);

                OrderItem orderItem = OrderItem.builder()
                        .order(order)
                        .product(product)
                        .productNameAr(product.getNameAr())
                        .productNameEn(product.getNameEn())
                        .sku(product.getSku())
                        .unitPrice(product.getPrice())
                        .unitCost(product.getCostPrice())
                        .quantity(1)
                        .lineTotal(product.getPrice())
                        .build();
                order.getItems().add(orderItem);
            }

            order.getStatusHistory().add(OrderStatusHistory.builder()
                    .order(order)
                    .previousStatus(null)
                    .newStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION.name())
                    .reason("تم إنشاء الطلب")
                    .build());
            order.getStatusHistory().add(OrderStatusHistory.builder()
                    .order(order)
                    .previousStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION.name())
                    .newStatus(OrderStatus.CONFIRMED.name())
                    .reason("تم تأكيد الطلب")
                    .build());

            orderRepository.save(order);
        }

        entityManager.flush();
        entityManager.clear();

        SessionFactory sessionFactory = entityManagerFactory.unwrap(SessionFactory.class);
        Statistics statistics = sessionFactory.getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        PagedOrdersResponse response = orderService.getAdminOrders(0, 20, null, null);
        long prepareStatementCount = statistics.getPrepareStatementCount();

        assertThat(response).isNotNull();
        assertThat(response.orders()).hasSize(orderCount);
        assertThat(response.totalElements()).isEqualTo(orderCount);

        for (OrderResponseDto dto : response.orders()) {
            assertThat(dto.getItems()).hasSize(itemsPerOrder);
            for (OrderItemDto itemDto : dto.getItems()) {
                assertThat(itemDto.getImageUrl())
                        .isNotBlank()
                        .startsWith("https://varellion.com/images/perf-");
            }
            assertThat(dto.getStatusHistory()).hasSizeGreaterThanOrEqualTo(2);
        }

        assertThat(prepareStatementCount)
                .as("Expected bounded SQL statements (<= 8) for 12 orders x 3 distinct products, eliminating N+1 cascade")
                .isPositive()
                .isLessThanOrEqualTo(8L);
    }
}
