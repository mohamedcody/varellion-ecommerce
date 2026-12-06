package com.varellion.store.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Structured product specification entry with bilingual label and value.
 */
public record ProductSpecificationDto(
        @NotBlank(message = "اسم المواصفة بالعربية مطلوب")
        @Size(max = 120, message = "اسم المواصفة لا يتجاوز 120 حرف")
        String labelAr,

        @NotBlank(message = "Specification English label is required")
        @Size(max = 120, message = "Specification English label must not exceed 120 characters")
        String labelEn,

        @NotBlank(message = "قيمة المواصفة بالعربية مطلوبة")
        @Size(max = 255, message = "قيمة المواصفة لا تتجاوز 255 حرف")
        String valueAr,

        @NotBlank(message = "Specification English value is required")
        @Size(max = 255, message = "Specification English value must not exceed 255 characters")
        String valueEn
) {
}
