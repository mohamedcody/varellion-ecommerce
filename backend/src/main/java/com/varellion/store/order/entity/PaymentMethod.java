package com.varellion.store.order.entity;

import com.varellion.store.common.exception.BusinessException;

import java.util.Locale;

/**
 * Persistent payment methods for customer orders.
 * {@link #UNKNOWN} is reserved for historical records whose original payment method
 * could not be verified during schema backfill and is never selectable at checkout.
 */
public enum PaymentMethod {
    CASH_ON_DELIVERY,
    CARD,
    INSTAPAY,
    VODAFONE_CASH,
    UNKNOWN;

    /**
     * Returns true only for payment methods that customers may select during checkout.
     */
    public boolean isSelectableForCheckout() {
        return this != UNKNOWN;
    }

    /**
     * Parses and validates a checkout payment method input string.
     * Null or blank values default to {@link #CASH_ON_DELIVERY} for backward compatibility.
     * Throws {@link BusinessException} if the value is unrecognized or {@link #UNKNOWN}.
     */
    public static PaymentMethod fromCheckoutInput(String raw) {
        if (raw == null || raw.isBlank()) {
            return CASH_ON_DELIVERY;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        PaymentMethod parsed;
        try {
            parsed = PaymentMethod.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("طريقة الدفع غير صالحة: " + raw.trim());
        }
        if (!parsed.isSelectableForCheckout()) {
            throw new BusinessException("طريقة الدفع غير متاحة لإتمام الطلب");
        }
        return parsed;
    }
}
