package com.varellion.store.admin.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * Request payload sent by administrators to record a physical warehouse return receipt
 * and selectively restock sellable units while logging damaged/rejected units.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateReturnReceiptRequest {

    @Size(max = 1000, message = "ملاحظات المستودع لا يمكن أن تتجاوز 1000 حرف")
    private String warehouseNotes;

    @NotEmpty(message = "يجب تحديد بند واحد على الأقل لإيصال الاستلام")
    @Valid
    private List<ReturnReceiptItemRequest> items;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReturnReceiptItemRequest {

        @NotNull(message = "معرف بند الطلب مطلوب")
        private UUID orderItemId;

        @NotNull(message = "الكمية الصالحة لإعادة التخزين مطلوبة")
        @Min(value = 0, message = "الكمية الصالحة لإعادة التخزين لا يمكن أن تكون سالبة")
        @Builder.Default
        private Integer acceptedSellableQty = 0;

        @NotNull(message = "الكمية التالفة مطلوبة")
        @Min(value = 0, message = "الكمية التالفة لا يمكن أن تكون سالبة")
        @Builder.Default
        private Integer damagedQty = 0;

        @Size(max = 500, message = "ملاحظات حالة المنتج لا يمكن أن تتجاوز 500 حرف")
        private String conditionNotes;
    }
}
