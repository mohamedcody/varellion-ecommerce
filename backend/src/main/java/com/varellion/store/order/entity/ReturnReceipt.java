package com.varellion.store.order.entity;

import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * JPA Entity representing a physical warehouse return receipt in public.return_receipts.
 * Persists an immutable idempotency key and line-item inspection results.
 */
@Entity
@Table(name = "return_receipts", schema = "public")
@Getter
@Setter
public class ReturnReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "receipt_id", nullable = false, updatable = false)
    private UUID receiptId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "received_by")
    private Long receivedBy;

    @Column(name = "warehouse_notes")
    private String warehouseNotes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @OneToMany(mappedBy = "returnReceipt", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @org.hibernate.annotations.BatchSize(size = 25)
    private List<ReturnReceiptItem> items = new ArrayList<>();

    public ReturnReceipt() {
    }

    @Builder
    public ReturnReceipt(
            UUID receiptId,
            Order order,
            String idempotencyKey,
            Long receivedBy,
            String warehouseNotes,
            OffsetDateTime createdAt,
            List<ReturnReceiptItem> items
    ) {
        this.receiptId = receiptId;
        this.order = order;
        this.idempotencyKey = idempotencyKey;
        this.receivedBy = receivedBy;
        this.warehouseNotes = warehouseNotes;
        this.createdAt = createdAt;
        this.items = items != null ? items : new ArrayList<>();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ReturnReceipt that = (ReturnReceipt) o;
        return receiptId != null && Objects.equals(receiptId, that.receiptId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
