package com.varellion.store.order.repository;

import com.varellion.store.order.entity.ReturnReceiptItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ReturnReceiptItemRepository extends JpaRepository<ReturnReceiptItem, UUID> {

    @Query("""
        SELECT COALESCE(SUM(rri.acceptedSellableQty + rri.damagedQty), 0)
        FROM ReturnReceiptItem rri
        WHERE rri.orderItem.orderItemId = :orderItemId
    """)
    Integer sumProcessedQuantityByOrderItemId(@Param("orderItemId") UUID orderItemId);

    List<ReturnReceiptItem> findByReturnReceiptReceiptId(UUID receiptId);
}
