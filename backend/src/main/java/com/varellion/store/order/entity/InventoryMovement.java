package com.varellion.store.order.entity;

import com.varellion.store.catalog.entity.Product;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * JPA Entity representing an immutable inventory ledger entry in public.inventory_movements.
 */
@Entity
@Table(name = "inventory_movements", schema = "public")
@Getter
@Setter
public class InventoryMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "movement_id", nullable = false, updatable = false)
    private UUID movementId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receipt_id")
    private ReturnReceipt receipt;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 40)
    private InventoryMovementType movementType;

    @Column(name = "quantity_delta", nullable = false)
    private Integer quantityDelta;

    @Column(name = "reserved_delta", nullable = false)
    private Integer reservedDelta = 0;

    @Column(name = "stock_after", nullable = false)
    private Integer stockAfter;

    @Column(name = "reserved_after", nullable = false)
    private Integer reservedAfter;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "reason")
    private String reason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public InventoryMovement() {
    }

    @Builder
    public InventoryMovement(
            UUID movementId,
            Product product,
            Order order,
            ReturnReceipt receipt,
            InventoryMovementType movementType,
            Integer quantityDelta,
            Integer reservedDelta,
            Integer stockAfter,
            Integer reservedAfter,
            Long actorId,
            String reason,
            OffsetDateTime createdAt
    ) {
        this.movementId = movementId;
        this.product = product;
        this.order = order;
        this.receipt = receipt;
        this.movementType = movementType;
        this.quantityDelta = quantityDelta;
        this.reservedDelta = reservedDelta != null ? reservedDelta : 0;
        this.stockAfter = stockAfter;
        this.reservedAfter = reservedAfter;
        this.actorId = actorId;
        this.reason = reason;
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        InventoryMovement that = (InventoryMovement) o;
        return movementId != null && Objects.equals(movementId, that.movementId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
