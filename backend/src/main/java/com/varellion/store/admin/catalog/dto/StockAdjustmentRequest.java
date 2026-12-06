package com.varellion.store.admin.catalog.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Payload sent by administrators to perform a delta-based stock adjustment with optimistic locking.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockAdjustmentRequest {

    @NotNull(message = "مقدار التعديل في المخزون مطلوب")
    private Integer delta;

    @NotNull(message = "إصدار المنتج المتوقع (expectedVersion) مطلوب لمنع تضارب التعديلات")
    private Long expectedVersion;

    @NotBlank(message = "سبب تعديل المخزون مطلوب")
    @Size(max = 500, message = "سبب التعديل لا يتجاوز 500 حرف")
    private String reason;

    @JsonIgnore
    @AssertTrue(message = "مقدار التعديل في المخزون يجب ألا يكون صفراً")
    public boolean isDeltaNonZero() {
        return delta == null || delta != 0;
    }
}
