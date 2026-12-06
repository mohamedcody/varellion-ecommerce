package com.varellion.store.admin.order.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Response DTO representing an auditable warehouse return receipt and its inspected line items.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnReceiptDto {

    private UUID receiptId;
    private UUID orderId;
    private String orderNumber;
    private String idempotencyKey;
    private Long receivedBy;
    private String warehouseNotes;
    private OffsetDateTime createdAt;
    private boolean idempotentReplay;
    private List<ReturnReceiptItemDto> items;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReturnReceiptItemDto {
        private UUID receiptItemId;
        private UUID orderItemId;
        private UUID productId;
        private String sku;
        private String productNameAr;
        private String productNameEn;
        private Integer orderedQuantity;
        private Integer acceptedSellableQty;
        private Integer damagedQty;
        private String conditionNotes;
    }
}
