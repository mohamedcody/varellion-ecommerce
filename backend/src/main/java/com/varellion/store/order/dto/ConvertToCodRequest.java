package com.varellion.store.order.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload to securely convert an unfulfilled order to Cash On Delivery (COD)
 * after a failed or cancelled online payment.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConvertToCodRequest {

    @NotBlank(message = "رقم الطلب مطلوب")
    private String orderNumber;

    private String phone;
}
