package com.varellion.store.shipping.controller;

import com.varellion.store.common.response.ApiResponse;
import com.varellion.store.shipping.ShippingRateCatalog;
import com.varellion.store.shipping.ShippingRateCatalog.ShippingCalculationDto;
import com.varellion.store.shipping.ShippingRateCatalog.ShippingRatesConfigDto;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/**
 * Public REST controller exposing authoritative shipping zones, governorate rates,
 * and dynamic shipping fee calculations.
 */
@RestController
@RequestMapping("/api/shipping-rates")
public class ShippingController {

    /**
     * Returns the canonical shipping zones, 27 Egyptian governorates, and free-shipping rules.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<ShippingRatesConfigDto>> getShippingRates() {
        return ResponseEntity.ok(ApiResponse.success(ShippingRateCatalog.getShippingRatesConfig()));
    }

    /**
     * Calculates the authoritative shipping quote for a given governorate and order subtotal.
     */
    @GetMapping("/calculate")
    public ResponseEntity<ApiResponse<ShippingCalculationDto>> calculateShipping(
            @RequestParam(required = false) String governorate,
            @RequestParam(required = false) BigDecimal subtotal
    ) {
        return ResponseEntity.ok(ApiResponse.success(ShippingRateCatalog.calculateQuote(governorate, subtotal)));
    }
}
