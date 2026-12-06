package com.varellion.store.order.repository;

import com.varellion.store.order.entity.ReturnReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReturnReceiptRepository extends JpaRepository<ReturnReceipt, UUID> {

    @Query("""
        SELECT DISTINCT r FROM ReturnReceipt r
        JOIN FETCH r.order
        LEFT JOIN FETCH r.items i
        LEFT JOIN FETCH i.orderItem
        LEFT JOIN FETCH i.product
        WHERE r.idempotencyKey = :idempotencyKey
    """)
    Optional<ReturnReceipt> findByIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);

    @Query("""
        SELECT DISTINCT r FROM ReturnReceipt r
        JOIN FETCH r.order o
        LEFT JOIN FETCH r.items i
        LEFT JOIN FETCH i.orderItem
        LEFT JOIN FETCH i.product
        WHERE LOWER(o.orderNumber) = LOWER(:orderNumber)
        ORDER BY r.createdAt DESC
    """)
    List<ReturnReceipt> findByOrderNumberWithDetails(@Param("orderNumber") String orderNumber);

    List<ReturnReceipt> findByOrderOrderIdOrderByCreatedAtAsc(UUID orderId);
}
