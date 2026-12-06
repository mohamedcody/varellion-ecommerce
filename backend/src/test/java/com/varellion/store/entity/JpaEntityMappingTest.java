package com.varellion.store.entity;

import com.varellion.store.cart.entity.Cart;
import com.varellion.store.cart.entity.CartItem;
import com.varellion.store.catalog.dto.ProductSpecificationDto;
import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.entity.ProductImage;
import com.varellion.store.customer.entity.Customer;
import com.varellion.store.customer.entity.CustomerAddress;
import com.varellion.store.order.entity.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import com.varellion.store.catalog.repository.ProductRepository;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(locations = "classpath:application-test.properties")
class JpaEntityMappingTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private ProductRepository productRepository;

    @Test
    @DisplayName("Should successfully persist and query Customer and CustomerAddress 1:1 mapping")
    void testCustomerAndAddressPersistence() {
        UUID customerId = UUID.randomUUID();
        Customer customer = Customer.builder()
                .userId(customerId)
                .fullName("Karim Ahmed")
                .phoneNumber("+201001234567")
                .isActive(true)
                .build();

        Customer persistedCustomer = entityManager.persistAndFlush(customer);
        assertThat(persistedCustomer.getUserId()).isEqualTo(customerId);

        CustomerAddress address = CustomerAddress.builder()
                .customer(persistedCustomer)
                .governorate("Cairo")
                .cityArea("New Cairo")
                .detailedAddress("Plot 42, 5th Settlement")
                .build();

        CustomerAddress persistedAddress = entityManager.persistAndFlush(address);
        assertThat(persistedAddress.getAddressId()).isNotNull();
        assertThat(persistedAddress.getCustomer().getUserId()).isEqualTo(customerId);
    }

    @Test
    @DisplayName("Should successfully persist Category, Product, and ProductImages hierarchy")
    void testCatalogHierarchyPersistence() {
        Category category = Category.builder()
                .nameAr("ساعات رجالي")
                .nameEn("Men Watches")
                .slug("men-watches")
                .descriptionAr("تشكيلة ساعات فاخرة")
                .descriptionEn("Luxury watches collection")
                .isActive(true)
                .build();

        Category persistedCategory = entityManager.persistAndFlush(category);
        assertThat(persistedCategory.getCategoryId()).isNotNull();

        ProductSpecificationDto spec = new ProductSpecificationDto(
                "اللون", "Color", "أسود كلاسيكي", "Classic Black"
        );
        Product product = Product.builder()
                .category(persistedCategory)
                .nameAr("ساعة كرونوغراف كلاسيك")
                .nameEn("Classic Chronograph Watch")
                .descriptionAr("ساعة بتصميم كلاسيكي أنيق")
                .descriptionEn("Classic watch with refined finishing")
                .sku("VAR-WAT-001")
                .price(new BigDecimal("2499.00"))
                .costPrice(new BigDecimal("1200.00"))
                .stockQuantity(15)
                .reservedQuantity(0)
                .isActive(true)
                .specifications(List.of(spec))
                .build();

        Product persistedProduct = entityManager.persistAndFlush(product);
        assertThat(persistedProduct.getProductId()).isNotNull();

        ProductImage image = ProductImage.builder()
                .product(persistedProduct)
                .imageUrl("https://images.varellion.com/watches/chrono-1.jpg")
                .isMain(true)
                .displayOrder(0)
                .build();

        ProductImage persistedImage = entityManager.persistAndFlush(image);
        assertThat(persistedImage.getImageId()).isNotNull();

        entityManager.clear();
        Product reloadedProduct = entityManager.find(Product.class, persistedProduct.getProductId());
        assertThat(reloadedProduct.getSpecifications()).containsExactly(spec);
    }

    @Test
    @DisplayName("Should successfully persist Cart and CartItem mapping")
    void testCartAndCartItemPersistence() {
        Customer customer = Customer.builder()
                .userId(UUID.randomUUID())
                .fullName("Omar Tarek")
                .phoneNumber("+201112223344")
                .isActive(true)
                .build();
        entityManager.persistAndFlush(customer);

        Category category = Category.builder()
                .nameAr("محافظ جلد")
                .nameEn("Leather Wallets")
                .slug("leather-wallets")
                .build();
        entityManager.persistAndFlush(category);

        Product product = Product.builder()
                .category(category)
                .nameAr("محفظة جلد طبيعي")
                .nameEn("Genuine Leather Wallet")
                .sku("VAR-WAL-001")
                .price(new BigDecimal("650.00"))
                .costPrice(new BigDecimal("300.00"))
                .stockQuantity(20)
                .reservedQuantity(0)
                .isActive(true)
                .build();
        entityManager.persistAndFlush(product);

        Cart cart = Cart.builder()
                .customer(customer)
                .build();
        Cart persistedCart = entityManager.persistAndFlush(cart);
        assertThat(persistedCart.getCartId()).isNotNull();

        CartItem item = CartItem.builder()
                .cart(persistedCart)
                .product(product)
                .quantity(2)
                .build();
        CartItem persistedItem = entityManager.persistAndFlush(item);
        assertThat(persistedItem.getCartItemId()).isNotNull();
        assertThat(persistedItem.getQuantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should successfully persist Order, OrderItem, and OrderStatusHistory with Enums")
    void testOrderLifecyclePersistence() {
        Customer customer = Customer.builder()
                .userId(UUID.randomUUID())
                .fullName("Sherif Mahmoud")
                .phoneNumber("+201223334455")
                .isActive(true)
                .build();
        entityManager.persistAndFlush(customer);

        Category category = Category.builder()
                .nameAr("إكسسوارات")
                .nameEn("Accessories")
                .slug("accessories")
                .build();
        entityManager.persistAndFlush(category);

        Product product = Product.builder()
                .category(category)
                .nameAr("كابل شحن سريع")
                .nameEn("Fast Charging Braided Cable")
                .sku("VAR-CAB-001")
                .price(new BigDecimal("299.00"))
                .costPrice(new BigDecimal("110.00"))
                .stockQuantity(50)
                .reservedQuantity(1)
                .isActive(true)
                .build();
        entityManager.persistAndFlush(product);

        Order order = Order.builder()
                .orderNumber("VAR-20261019-0001")
                .customer(customer)
                .customerName("Sherif Mahmoud")
                .customerPhone("+201223334455")
                .shippingGovernorate("Giza")
                .shippingCityArea("Sheikh Zayed")
                .shippingDetailedAddress("Building 15, District 4")
                .currency("EGP")
                .subtotal(new BigDecimal("299.00"))
                .discountTotal(BigDecimal.ZERO)
                .shippingFee(new BigDecimal("50.00"))
                .totalAmount(new BigDecimal("349.00"))
                .orderStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION)
                .shippingFeeStatus(ShippingFeeStatus.CONFIRMED)
                .confirmationDeadline(OffsetDateTime.now().plusHours(24))
                .build();

        Order persistedOrder = entityManager.persistAndFlush(order);
        assertThat(persistedOrder.getOrderId()).isNotNull();
        assertThat(persistedOrder.getOrderStatus()).isEqualTo(OrderStatus.PENDING_CUSTOMER_CONFIRMATION);

        OrderItem orderItem = OrderItem.builder()
                .order(persistedOrder)
                .product(product)
                .productNameAr(product.getNameAr())
                .productNameEn(product.getNameEn())
                .sku(product.getSku())
                .unitPrice(product.getPrice())
                .unitCost(product.getCostPrice())
                .quantity(1)
                .lineTotal(new BigDecimal("299.00"))
                .build();

        OrderItem persistedOrderItem = entityManager.persistAndFlush(orderItem);
        assertThat(persistedOrderItem.getOrderItemId()).isNotNull();

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(persistedOrder)
                .previousStatus(null)
                .newStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION.name())
                .reason("Order created by customer via checkout")
                .actorId(1L)
                .build();

        OrderStatusHistory persistedHistory = entityManager.persistAndFlush(history);
        assertThat(persistedHistory.getHistoryId()).isNotNull();

        // Update order status to DELIVERED in database
        persistedOrder.setOrderStatus(OrderStatus.DELIVERED);
        entityManager.persistAndFlush(persistedOrder);

        OrderStatusHistory deliveredHistory = OrderStatusHistory.builder()
                .order(persistedOrder)
                .previousStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION.name())
                .newStatus(OrderStatus.DELIVERED.name())
                .reason("تم تسليم الشحنة بنجاح للعميل")
                .actorId(null)
                .build();
        entityManager.persistAndFlush(deliveredHistory);

        entityManager.clear();

        Order reloadedOrder = entityManager.find(Order.class, persistedOrder.getOrderId());
        assertThat(reloadedOrder).isNotNull();
        assertThat(reloadedOrder.getOrderStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(reloadedOrder.getStatusHistory()).hasSize(2);
        assertThat(reloadedOrder.getStatusHistory().get(1).getNewStatus()).isEqualTo(OrderStatus.DELIVERED.name());
    }

    @Test
    @DisplayName("Should successfully query ProductRepository.findFilteredProducts with nulls, category and search")
    void testProductRepositoryFiltering() {
        Category category = Category.builder()
                .nameAr("إكسسوارات تجريبية")
                .nameEn("Test Accessories")
                .slug("test-acc")
                .isActive(true)
                .build();
        entityManager.persistAndFlush(category);

        Product product = Product.builder()
                .category(category)
                .nameAr("خاتم فضة أصلي")
                .nameEn("Original Silver Ring")
                .sku("VAR-RING-01")
                .price(new BigDecimal("450.00"))
                .costPrice(new BigDecimal("200.00"))
                .stockQuantity(10)
                .reservedQuantity(0)
                .isActive(true)
                .build();
        entityManager.persistAndFlush(product);

        // Test with nulls
        Page<Product> pageAll = productRepository.findFilteredProducts(null, null, PageRequest.of(0, 10));
        assertThat(pageAll.getContent()).isNotEmpty();

        // Test with category
        Page<Product> pageCategory = productRepository.findFilteredProducts("test-acc", null, PageRequest.of(0, 10));
        assertThat(pageCategory.getContent()).isNotEmpty();

        // Test with search
        Page<Product> pageSearch = productRepository.findFilteredProducts(null, "فضة", PageRequest.of(0, 10));
        assertThat(pageSearch.getContent()).isNotEmpty();
    }
}
