package com.varellion.store.order.entity;

import com.varellion.store.catalog.entity.Product;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.Objects;
import java.util.UUID;

/**
 * JPA Entity representing an inspected line item within a warehouse ReturnReceipt.
 */
@Entity
@Table(
    name = "return_receipt_items",
    schema = "public",
    uniqueConstraints = @UniqueConstraint(name = "uq_receipt_order_item", columnNames = {"receipt_id", "order_item_id"})
)
@Getter
@Setter
public class ReturnReceiptItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "receipt_item_id", nullable = false, updatable = false)
    private UUID receiptItemId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receipt_id", nullable = false)
    private ReturnReceipt returnReceipt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id", nullable = false)
    private OrderItem orderItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(name = "accepted_sellable_qty", nullable = false)
    private Integer acceptedSellableQty;

    @Column(name = "damaged_qty", nullable = false)
    private Integer damagedQty;

    @Column(name = "condition_notes")
    private String conditionNotes;

    public ReturnReceiptItem() {
    }

    @Builder
    public ReturnReceiptItem(
            UUID receiptItemId,
            ReturnReceipt returnReceipt,
            OrderItem orderItem,
            Product product,
            Integer acceptedSellableQty,
            Integer damagedQty,
            String conditionNotes
    ) {
        this.receiptItemId = receiptItemId;
        this.returnReceipt = returnReceipt;
        this.orderItem = orderItem;
        this.product = product;
        this.acceptedSellableQty = acceptedSellableQty != null ? acceptedSellableQty : 0;
        this.damagedQty = damagedQty != null ? damagedQty : 0;
        this.conditionNotes = conditionNotes;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ReturnReceiptItem that = (ReturnReceiptItem) o;
        return receiptItemId != null && Objects.equals(receiptItemId, that.receiptItemId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
