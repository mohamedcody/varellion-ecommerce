package com.varellion.store.order.entity;

/**
 * Valid inventory ledger movement types enforced by public.inventory_movements.
 */
public enum InventoryMovementType {
    RESERVATION_CREATED,
    RESERVATION_RELEASED,
    RESERVATION_EXPIRED,
    SHIPMENT_DEDUCTED,
    RETURN_RESTOCKED,
    RETURN_DAMAGED,
    ADMIN_ADJUSTMENT
}
