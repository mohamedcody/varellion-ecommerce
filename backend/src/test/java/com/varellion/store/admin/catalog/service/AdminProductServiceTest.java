package com.varellion.store.admin.catalog.service;

import com.varellion.store.admin.catalog.dto.AdminProductDto;
import com.varellion.store.admin.catalog.dto.CreateProductRequest;
import com.varellion.store.admin.catalog.dto.PagedAdminProductsResponse;
import com.varellion.store.admin.catalog.dto.StockAdjustmentRequest;
import com.varellion.store.admin.catalog.dto.UpdateProductRequest;
import com.varellion.store.catalog.dto.ProductSpecificationDto;
import com.varellion.store.catalog.entity.Category;
import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.entity.ProductImage;
import com.varellion.store.catalog.repository.CategoryRepository;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.common.exception.BusinessException;
import com.varellion.store.common.exception.ResourceNotFoundException;
import com.varellion.store.order.entity.InventoryMovement;
import com.varellion.store.order.entity.InventoryMovementType;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private InventoryMovementRepository inventoryMovementRepository;

    @InjectMocks
    private AdminProductService adminProductService;

    private Category sampleCategory;
    private Product sampleProduct;
    private UUID productId;
    private UUID categoryId;

    @BeforeEach
    void setUp() {
        categoryId = UUID.randomUUID();
        productId = UUID.randomUUID();

        sampleCategory = Category.builder()
                .categoryId(categoryId)
                .nameAr("ساعات يد")
                .nameEn("Watches")
                .slug("luxury-watches")
                .isActive(true)
                .build();

        sampleProduct = Product.builder()
                .productId(productId)
                .version(0L)
                .category(sampleCategory)
                .nameAr("ساعة ملكية فاخرة")
                .nameEn("Royal Luxury Watch")
                .descriptionAr("وصف عربي")
                .descriptionEn("English description")
                .sku("VAR-WAT-001")
                .price(new BigDecimal("5000.00"))
                .costPrice(new BigDecimal("2500.00"))
                .stockQuantity(10)
                .reservedQuantity(2)
                .isActive(true)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .images(new ArrayList<>())
                .build();

        sampleProduct.getImages().add(ProductImage.builder()
                .product(sampleProduct)
                .imageId(UUID.randomUUID())
                .imageUrl("https://varellion.com/img1.jpg")
                .isMain(true)
                .displayOrder(0)
                .build());
    }

    @Test
    @DisplayName("getAdminProducts: Returns paged response with mapped DTOs")
    void getAdminProducts_ReturnsPagedDto() {
        Page<Product> pagedResult = new PageImpl<>(List.of(sampleProduct));
        when(productRepository.findAdminProducts(eq("luxury-watches"), eq("ساعة"), eq(true), any(Pageable.class)))
                .thenReturn(pagedResult);

        PagedAdminProductsResponse response = adminProductService.getAdminProducts(
                "luxury-watches", "ساعة", true, 0, 10, "price", "ASC"
        );

        assertThat(response).isNotNull();
        assertThat(response.getProducts()).hasSize(1);
        assertThat(response.getProducts().get(0).getSku()).isEqualTo("VAR-WAT-001");
        assertThat(response.getProducts().get(0).getAvailableStock()).isEqualTo(8); // 10 - 2
    }

    @Test
    @DisplayName("getAdminProductById: Returns DTO when product exists")
    void getAdminProductById_Success() {
        when(productRepository.findByIdWithDetailsAdmin(productId)).thenReturn(Optional.of(sampleProduct));

        AdminProductDto dto = adminProductService.getAdminProductById(productId);

        assertThat(dto).isNotNull();
        assertThat(dto.getProductId()).isEqualTo(productId);
        assertThat(dto.getVersion()).isEqualTo(0L);
        assertThat(dto.getCategoryNameAr()).isEqualTo("ساعات يد");
    }

    @Test
    @DisplayName("getAdminProductById: Throws ResourceNotFoundException when product does not exist")
    void getAdminProductById_NotFound() {
        when(productRepository.findByIdWithDetailsAdmin(productId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminProductService.getAdminProductById(productId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("المنتج المطلوب غير موجود");
    }

    @Test
    @DisplayName("createProduct: Successfully creates product with images")
    void createProduct_Success() {
        CreateProductRequest request = CreateProductRequest.builder()
                .categoryId(categoryId)
                .nameAr("ساعة جديدة")
                .nameEn("New Watch")
                .sku("VAR-NEW-001")
                .price(new BigDecimal("4000.00"))
                .costPrice(new BigDecimal("2000.00"))
                .stockQuantity(15)
                .isActive(true)
                .images(List.of(new CreateProductRequest.ProductImageInputDto("https://varellion.com/new.jpg", true, 0)))
                .build();

        when(productRepository.existsBySkuIgnoreCase("VAR-NEW-001")).thenReturn(false);
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(sampleCategory));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product p = invocation.getArgument(0);
            p.setProductId(UUID.randomUUID());
            return p;
        });

        AdminProductDto created = adminProductService.createProduct(request);

        assertThat(created).isNotNull();
        assertThat(created.getSku()).isEqualTo("VAR-NEW-001");
        assertThat(created.getImages()).hasSize(1);

        ArgumentCaptor<InventoryMovement> movementCaptor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movementCaptor.capture());
        assertThat(movementCaptor.getValue().getMovementType()).isEqualTo(InventoryMovementType.ADMIN_ADJUSTMENT);
        assertThat(movementCaptor.getValue().getQuantityDelta()).isEqualTo(15);
        assertThat(movementCaptor.getValue().getStockAfter()).isEqualTo(15);
        assertThat(movementCaptor.getValue().getReservedAfter()).isZero();
    }

    @Test
    @DisplayName("createProduct: Throws BusinessException 409 when SKU already exists")
    void createProduct_DuplicateSku() {
        CreateProductRequest request = CreateProductRequest.builder()
                .sku("VAR-WAT-001")
                .build();

        when(productRepository.existsBySkuIgnoreCase("VAR-WAT-001")).thenReturn(true);

        assertThatThrownBy(() -> adminProductService.createProduct(request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasMessageContaining("مسجل بالفعل لمنتج آخر");
    }

    @Test
    @DisplayName("createProduct: Throws BusinessException 400 when active product has zero price")
    void createProduct_ActiveZeroPrice() {
        CreateProductRequest request = CreateProductRequest.builder()
                .sku("VAR-ZERO-001")
                .price(BigDecimal.ZERO)
                .isActive(true)
                .build();

        when(productRepository.existsBySkuIgnoreCase("VAR-ZERO-001")).thenReturn(false);

        assertThatThrownBy(() -> adminProductService.createProduct(request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("لا يمكن تفعيل منتج بسعر صفر أو أقل");
    }

    @Test
    @DisplayName("createProduct: Throws ResourceNotFoundException when category not found")
    void createProduct_CategoryNotFound() {
        CreateProductRequest request = CreateProductRequest.builder()
                .categoryId(categoryId)
                .sku("VAR-NEW-002")
                .price(new BigDecimal("100.00"))
                .isActive(true)
                .nameAr("اسم عربي")
                .nameEn("English Name")
                .build();

        when(productRepository.existsBySkuIgnoreCase("VAR-NEW-002")).thenReturn(false);
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminProductService.createProduct(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("القسم المختار غير موجود");
    }

    @Test
    @DisplayName("updateProduct: Successfully updates product metadata and preserves existing images when images is null")
    void updateProduct_PreservesImagesWhenNull() {
        UpdateProductRequest request = UpdateProductRequest.builder()
                .categoryId(categoryId)
                .nameAr("ساعة محدثة")
                .nameEn("Updated Watch")
                .sku("VAR-WAT-001")
                .price(new BigDecimal("5500.00"))
                .stockQuantity(15)
                .isActive(true)
                .version(0L)
                .images(null) // null should preserve existing images
                .build();

        when(productRepository.findByIdWithDetailsAdmin(productId)).thenReturn(Optional.of(sampleProduct));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductDto updated = adminProductService.updateProduct(productId, request);

        assertThat(updated).isNotNull();
        assertThat(updated.getPrice()).isEqualByComparingTo("5500.00");
        assertThat(updated.getImages()).hasSize(1);

        ArgumentCaptor<InventoryMovement> movementCaptor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movementCaptor.capture());
        assertThat(movementCaptor.getValue().getMovementType()).isEqualTo(InventoryMovementType.ADMIN_ADJUSTMENT);
        assertThat(movementCaptor.getValue().getQuantityDelta()).isEqualTo(5);
        assertThat(movementCaptor.getValue().getStockAfter()).isEqualTo(15);
    }

    @Test
    @DisplayName("updateProduct: Throws BusinessException 400 when stockQuantity is less than reservedQuantity")
    void updateProduct_StockLowerThanReserved() {
        UpdateProductRequest request = UpdateProductRequest.builder()
                .categoryId(categoryId)
                .sku("VAR-WAT-001")
                .price(new BigDecimal("5000.00"))
                .stockQuantity(1) // reserved is 2
                .isActive(true)
                .version(0L)
                .nameAr("ساعة")
                .nameEn("Watch")
                .build();

        when(productRepository.findByIdWithDetailsAdmin(productId)).thenReturn(Optional.of(sampleProduct));

        assertThatThrownBy(() -> adminProductService.updateProduct(productId, request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("لا يمكن تقليل كمية المخزون عن الكمية المحجوزة للطلبات الحالية");
    }

    @Test
    @DisplayName("updateProduct: Throws BusinessException 409 when changing SKU to an already used SKU")
    void updateProduct_DuplicateSkuOnUpdate() {
        UpdateProductRequest request = UpdateProductRequest.builder()
                .categoryId(categoryId)
                .sku("VAR-WAT-EXISTING")
                .version(0L)
                .build();

        when(productRepository.findByIdWithDetailsAdmin(productId)).thenReturn(Optional.of(sampleProduct));
        when(productRepository.existsBySkuIgnoreCase("VAR-WAT-EXISTING")).thenReturn(true);

        assertThatThrownBy(() -> adminProductService.updateProduct(productId, request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasMessageContaining("مسجل بالفعل لمنتج آخر");
    }

    @Test
    @DisplayName("updateProduct: Throws ObjectOptimisticLockingFailureException when client version is stale")
    void updateProduct_StaleVersion_ThrowsOptimisticLock() {
        sampleProduct.setVersion(2L);
        UpdateProductRequest request = UpdateProductRequest.builder()
                .categoryId(categoryId)
                .nameAr("ساعة محدثة")
                .nameEn("Updated Watch")
                .sku("VAR-WAT-001")
                .price(new BigDecimal("5500.00"))
                .costPrice(new BigDecimal("2500.00"))
                .stockQuantity(15)
                .isActive(true)
                .version(1L)
                .build();

        when(productRepository.findByIdWithDetailsAdmin(productId)).thenReturn(Optional.of(sampleProduct));

        assertThatThrownBy(() -> adminProductService.updateProduct(productId, request))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("adjustProductStock: Positive delta updates stockQuantity and preserves reservedQuantity")
    void adjustProductStock_PositiveDelta_Success() {
        StockAdjustmentRequest request = StockAdjustmentRequest.builder()
                .delta(5)
                .expectedVersion(0L)
                .reason("استلام شحنة جديدة")
                .build();

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(sampleProduct));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductDto result = adminProductService.adjustProductStock(productId, request);

        assertThat(result.getStockQuantity()).isEqualTo(15);
        assertThat(result.getReservedQuantity()).isEqualTo(2);
        assertThat(result.getAvailableStock()).isEqualTo(13);
        verify(productRepository).saveAndFlush(sampleProduct);

        ArgumentCaptor<InventoryMovement> movementCaptor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movementCaptor.capture());
        assertThat(movementCaptor.getValue().getMovementType()).isEqualTo(InventoryMovementType.ADMIN_ADJUSTMENT);
        assertThat(movementCaptor.getValue().getQuantityDelta()).isEqualTo(5);
        assertThat(movementCaptor.getValue().getStockAfter()).isEqualTo(15);
        assertThat(movementCaptor.getValue().getReservedAfter()).isEqualTo(2);
        assertThat(movementCaptor.getValue().getReason()).isEqualTo("استلام شحنة جديدة");
    }

    @Test
    @DisplayName("adjustProductStock: Negative delta decreases stockQuantity when remaining >= reservedQuantity")
    void adjustProductStock_NegativeDelta_Success() {
        StockAdjustmentRequest request = StockAdjustmentRequest.builder()
                .delta(-3)
                .expectedVersion(0L)
                .reason("تالف بالمخزن")
                .build();

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(sampleProduct));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductDto result = adminProductService.adjustProductStock(productId, request);

        assertThat(result.getStockQuantity()).isEqualTo(7);
        assertThat(result.getReservedQuantity()).isEqualTo(2);
        assertThat(result.getAvailableStock()).isEqualTo(5);

        ArgumentCaptor<InventoryMovement> movementCaptor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movementCaptor.capture());
        assertThat(movementCaptor.getValue().getMovementType()).isEqualTo(InventoryMovementType.ADMIN_ADJUSTMENT);
        assertThat(movementCaptor.getValue().getQuantityDelta()).isEqualTo(-3);
        assertThat(movementCaptor.getValue().getStockAfter()).isEqualTo(7);
        assertThat(movementCaptor.getValue().getReservedAfter()).isEqualTo(2);
        assertThat(movementCaptor.getValue().getReason()).isEqualTo("تالف بالمخزن");
    }

    @Test
    @DisplayName("adjustProductStock: Throws ObjectOptimisticLockingFailureException when expectedVersion is stale")
    void adjustProductStock_StaleVersion_ThrowsOptimisticLock() {
        sampleProduct.setVersion(3L);
        StockAdjustmentRequest request = StockAdjustmentRequest.builder()
                .delta(4)
                .expectedVersion(2L)
                .reason("جرد دوري")
                .build();

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(sampleProduct));

        assertThatThrownBy(() -> adminProductService.adjustProductStock(productId, request))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("adjustProductStock: Throws BusinessException 400 when delta is zero")
    void adjustProductStock_ZeroDelta_ThrowsBadRequest() {
        StockAdjustmentRequest request = StockAdjustmentRequest.builder()
                .delta(0)
                .expectedVersion(0L)
                .reason("تعديل صفر")
                .build();

        assertThatThrownBy(() -> adminProductService.adjustProductStock(productId, request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
        verify(productRepository, never()).findByIdForUpdate(any());
    }

    @Test
    @DisplayName("adjustProductStock: Throws BusinessException 400 when resulting stock is negative")
    void adjustProductStock_BelowZero_ThrowsBadRequest() {
        StockAdjustmentRequest request = StockAdjustmentRequest.builder()
                .delta(-15)
                .expectedVersion(0L)
                .reason("خصم زائد")
                .build();

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(sampleProduct));

        assertThatThrownBy(() -> adminProductService.adjustProductStock(productId, request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("أقل من الصفر");
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("adjustProductStock: Throws BusinessException 400 when resulting stock is less than reservedQuantity")
    void adjustProductStock_BelowReserved_ThrowsBadRequest() {
        StockAdjustmentRequest request = StockAdjustmentRequest.builder()
                .delta(-9) // 10 - 9 = 1 < reserved (2)
                .expectedVersion(0L)
                .reason("خصم مخزون")
                .build();

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(sampleProduct));

        assertThatThrownBy(() -> adminProductService.adjustProductStock(productId, request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("الكمية المحجوزة");
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("adjustProductStock: Throws ResourceNotFoundException when product does not exist")
    void adjustProductStock_ProductNotFound_ThrowsResourceNotFound() {
        StockAdjustmentRequest request = StockAdjustmentRequest.builder()
                .delta(5)
                .expectedVersion(0L)
                .reason("إضافة")
                .build();

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminProductService.adjustProductStock(productId, request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("المنتج المطلوب غير موجود");
    }

    @Test
    @DisplayName("toggleProductStatus: Successfully toggles status to false and true")
    void toggleProductStatus_Success() {
        when(productRepository.findById(productId)).thenReturn(Optional.of(sampleProduct));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductDto deactivated = adminProductService.toggleProductStatus(productId, false);
        assertThat(deactivated.getIsActive()).isFalse();

        AdminProductDto reactivated = adminProductService.toggleProductStatus(productId, true);
        assertThat(reactivated.getIsActive()).isTrue();
    }

    @Test
    @DisplayName("toggleProductStatus: Throws BusinessException 400 when activating product with zero price")
    void toggleProductStatus_ZeroPriceGuard() {
        sampleProduct.setPrice(BigDecimal.ZERO);
        when(productRepository.findById(productId)).thenReturn(Optional.of(sampleProduct));

        assertThatThrownBy(() -> adminProductService.toggleProductStatus(productId, true))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("لا يمكن تفعيل منتج بسعر صفر أو أقل");
    }

    @Test
    @DisplayName("deleteProduct: Permanently hard-deletes product when no order history exists")
    void deleteProduct_HardDelete_WhenNoOrderHistory() {
        when(productRepository.findById(productId)).thenReturn(Optional.of(sampleProduct));
        when(orderItemRepository.existsByProductId(productId)).thenReturn(false);

        String message = adminProductService.deleteProduct(productId);

        assertThat(message).contains("تم حذف المنتج نهائياً بنجاح");
        verify(productRepository).delete(sampleProduct);
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("deleteProduct: Soft-deletes (archives) product when order history exists")
    void deleteProduct_SoftDelete_WhenOrderHistoryExists() {
        when(productRepository.findById(productId)).thenReturn(Optional.of(sampleProduct));
        when(orderItemRepository.existsByProductId(productId)).thenReturn(true);

        String message = adminProductService.deleteProduct(productId);

        assertThat(message).contains("تم أرشفة المنتج بنجاح وإلغاء تفعيله");
        assertThat(sampleProduct.getIsActive()).isFalse();
        verify(productRepository).saveAndFlush(sampleProduct);
        verify(productRepository, never()).delete(any());
    }

    @Test
    @DisplayName("createProduct: Sanitizes and persists specifications, defaulting to empty list when null")
    void createProduct_MapsSpecifications() {
        ProductSpecificationDto rawSpec = new ProductSpecificationDto(" اللون ", " Color ", " أسود ", " Black ");
        CreateProductRequest request = CreateProductRequest.builder()
                .categoryId(categoryId)
                .nameAr("ساعة كلاسيك")
                .nameEn("Classic Watch")
                .sku("VAR-SPEC-001")
                .price(new BigDecimal("1900.00"))
                .costPrice(new BigDecimal("900.00"))
                .stockQuantity(0)
                .isActive(true)
                .specifications(List.of(rawSpec))
                .build();

        when(productRepository.existsBySkuIgnoreCase("VAR-SPEC-001")).thenReturn(false);
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(sampleCategory));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductDto created = adminProductService.createProduct(request);

        assertThat(created.getSpecifications()).containsExactly(
                new ProductSpecificationDto("اللون", "Color", "أسود", "Black")
        );
    }

    @Test
    @DisplayName("updateProduct: Preserves specifications when null and replaces when provided")
    void updateProduct_SpecificationsBehavior() {
        ProductSpecificationDto existingSpec = new ProductSpecificationDto("اللون", "Color", "أزرق", "Blue");
        sampleProduct.setSpecifications(new ArrayList<>(List.of(existingSpec)));

        UpdateProductRequest preserveRequest = UpdateProductRequest.builder()
                .categoryId(categoryId)
                .nameAr("ساعة محدثة")
                .nameEn("Updated Watch")
                .sku("VAR-WAT-001")
                .price(new BigDecimal("5000.00"))
                .costPrice(new BigDecimal("2500.00"))
                .stockQuantity(10)
                .isActive(true)
                .version(0L)
                .specifications(null)
                .build();

        when(productRepository.findByIdWithDetailsAdmin(productId)).thenReturn(Optional.of(sampleProduct));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductDto preserved = adminProductService.updateProduct(productId, preserveRequest);
        assertThat(preserved.getSpecifications()).containsExactly(existingSpec);

        ProductSpecificationDto updatedSpec = new ProductSpecificationDto("الفحص", "Inspection", "معاينة قبل الاستلام", "Inspection on delivery");
        UpdateProductRequest replaceRequest = UpdateProductRequest.builder()
                .categoryId(categoryId)
                .nameAr("ساعة محدثة")
                .nameEn("Updated Watch")
                .sku("VAR-WAT-001")
                .price(new BigDecimal("5000.00"))
                .costPrice(new BigDecimal("2500.00"))
                .stockQuantity(10)
                .isActive(true)
                .version(0L)
                .specifications(List.of(updatedSpec))
                .build();

        AdminProductDto replaced = adminProductService.updateProduct(productId, replaceRequest);
        assertThat(replaced.getSpecifications()).containsExactly(updatedSpec);
    }
}
