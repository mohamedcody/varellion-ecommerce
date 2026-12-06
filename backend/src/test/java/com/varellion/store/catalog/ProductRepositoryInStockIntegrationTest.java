package com.varellion.store.catalog;

import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.CategoryRepository;
import com.varellion.store.catalog.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(
        locations = "classpath:application-test.properties",
        properties = "spring.datasource.password="
)
class ProductRepositoryInStockIntegrationTest {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private TestEntityManager entityManager;

    @BeforeEach
    void setUp() {
        Category activeCategory = categoryRepository.save(Category.builder()
                .nameAr("الساعات الفاخرة")
                .nameEn("Luxury Watches")
                .slug("watches")
                .isActive(true)
                .build());

        Product available = buildProduct(
                activeCategory,
                "VAR-AVAIL-01",
                "ساعة متاحة",
                "Available Watch",
                true,
                10,
                2
        );
        Product zeroStock = buildProduct(
                activeCategory,
                "VAR-ZERO-02",
                "ساعة نفدت",
                "Zero Stock Watch",
                true,
                0,
                0
        );
        Product fullyReserved = buildProduct(
                activeCategory,
                "VAR-RESV-03",
                "ساعة محجوزة بالكامل",
                "Fully Reserved Watch",
                true,
                3,
                3
        );
        Product inactiveOutOfStock = buildProduct(
                activeCategory,
                "VAR-INACT-04",
                "ساعة غير نشطة",
                "Inactive Out Of Stock Watch",
                false,
                0,
                0
        );

        productRepository.saveAll(List.of(available, zeroStock, fullyReserved, inactiveOutOfStock));
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("CAT-02: inStock=true returns ONLY active products with (stock - reserved) > 0")
    void shouldReturnOnlyInStockActiveProductsWhenInStockIsTrue() {
        Page<Product> result = productRepository.findFilteredProducts(
                null, null, Boolean.TRUE, PageRequest.of(0, 10));

        assertThat(result.getTotalElements()).isEqualTo(1L);
        assertThat(result.getContent())
                .extracting(Product::getSku)
                .containsExactly("VAR-AVAIL-01");

        // Page size 1 forces Spring Data JPA to execute countQuery alongside data query
        Page<Product> pagedResult = productRepository.findFilteredProducts(
                null, null, Boolean.TRUE, PageRequest.of(0, 1));
        assertThat(pagedResult.getTotalElements()).isEqualTo(1L);
        assertThat(pagedResult.getTotalPages()).isEqualTo(1);
    }

    @Test
    @DisplayName("CAT-02: inStock=false returns ONLY active out-of-stock/fully-reserved products and excludes available and inactive")
    void shouldReturnOnlyOutOfStockActiveProductsWhenInStockIsFalse() {
        Page<Product> result = productRepository.findFilteredProducts(
                null, null, Boolean.FALSE, PageRequest.of(0, 10));

        assertThat(result.getTotalElements()).isEqualTo(2L);
        assertThat(result.getContent())
                .extracting(Product::getSku)
                .containsExactlyInAnyOrder("VAR-ZERO-02", "VAR-RESV-03")
                .doesNotContain("VAR-AVAIL-01", "VAR-INACT-04");

        // Page size 1 (< 2 matching items) forces countQuery execution to verify Page.totalElements parity
        Sort bySkuAsc = Sort.by(Sort.Direction.ASC, "sku");
        Page<Product> firstPage = productRepository.findFilteredProducts(
                null, null, Boolean.FALSE, PageRequest.of(0, 1, bySkuAsc));
        Page<Product> secondPage = productRepository.findFilteredProducts(
                null, null, Boolean.FALSE, PageRequest.of(1, 1, bySkuAsc));

        assertThat(firstPage.getTotalElements()).isEqualTo(2L);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent()).extracting(Product::getSku).containsExactly("VAR-RESV-03");
        assertThat(secondPage.getTotalElements()).isEqualTo(2L);
        assertThat(secondPage.getContent()).extracting(Product::getSku).containsExactly("VAR-ZERO-02");
    }

    @Test
    @DisplayName("CAT-02: inStock=null returns all 3 active products regardless of stock and excludes inactive")
    void shouldReturnAllActiveProductsWhenInStockIsNull() {
        Page<Product> result = productRepository.findFilteredProducts(
                null, null, null, PageRequest.of(0, 10));

        assertThat(result.getTotalElements()).isEqualTo(3L);
        assertThat(result.getContent())
                .extracting(Product::getSku)
                .containsExactlyInAnyOrder("VAR-AVAIL-01", "VAR-ZERO-02", "VAR-RESV-03")
                .doesNotContain("VAR-INACT-04");

        // Page size 2 forces countQuery execution for inStock=null
        Page<Product> pagedResult = productRepository.findFilteredProducts(
                null, null, null, PageRequest.of(0, 2, Sort.by(Sort.Direction.ASC, "sku")));
        assertThat(pagedResult.getTotalElements()).isEqualTo(3L);
        assertThat(pagedResult.getTotalPages()).isEqualTo(2);

        // 3-arg default method delegates with inStock=null
        Page<Product> defaultOverloadResult = productRepository.findFilteredProducts(
                null, null, PageRequest.of(0, 10));
        assertThat(defaultOverloadResult.getTotalElements()).isEqualTo(3L);
    }

    @Test
    @DisplayName("CAT-02: inStock=false composes accurately with categorySlug and search filters")
    void shouldComposeInStockFalseWithCategoryAndSearchFilters() {
        Page<Product> result = productRepository.findFilteredProducts(
                "watches", "Reserved", Boolean.FALSE, PageRequest.of(0, 10));

        assertThat(result.getTotalElements()).isEqualTo(1L);
        assertThat(result.getContent())
                .extracting(Product::getSku)
                .containsExactly("VAR-RESV-03");
    }

    private Product buildProduct(
            Category category,
            String sku,
            String nameAr,
            String nameEn,
            boolean isActive,
            int stockQuantity,
            int reservedQuantity
    ) {
        return Product.builder()
                .category(category)
                .sku(sku)
                .nameAr(nameAr)
                .nameEn(nameEn)
                .price(new BigDecimal("1500.00"))
                .costPrice(new BigDecimal("800.00"))
                .stockQuantity(stockQuantity)
                .reservedQuantity(reservedQuantity)
                .isActive(isActive)
                .build();
    }
}
