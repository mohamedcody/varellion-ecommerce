package com.varellion.store.order.repository;

import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrderRepository extends JpaRepository<Order, UUID> {

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items WHERE LOWER(o.orderNumber) = LOWER(:orderNumber)")
    Optional<Order> findByOrderNumberWithDetails(@Param("orderNumber") String orderNumber);

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items WHERE o.orderId = :orderId")
    Optional<Order> findByIdWithDetails(@Param("orderId") UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items WHERE LOWER(o.orderNumber) = LOWER(:orderNumber)")
    Optional<Order> findByOrderNumberWithDetailsForUpdate(@Param("orderNumber") String orderNumber);

    /**
     * Claims the oldest expired pending order in PostgreSQL using FOR UPDATE SKIP LOCKED
     * so concurrent workers never block on or double-process the same row.
     */
    @Query(value = """
        SELECT o.order_id
        FROM public.orders o
        WHERE o.order_status = 'PENDING_CUSTOMER_CONFIRMATION'
          AND (
               (o.confirmation_deadline IS NOT NULL AND o.confirmation_deadline <= :nowCutoff)
            OR (o.confirmation_deadline IS NULL AND o.created_at <= :legacyCutoff)
          )
        ORDER BY COALESCE(o.confirmation_deadline, o.created_at) ASC
        LIMIT 1
        FOR UPDATE SKIP LOCKED
    """, nativeQuery = true)
    Optional<UUID> findNextExpiredOrderIdSkipLocked(
            @Param("nowCutoff") OffsetDateTime nowCutoff,
            @Param("legacyCutoff") OffsetDateTime legacyCutoff
    );

    /**
     * Claims the oldest expired pending order in PostgreSQL while excluding orders already
     * attempted in the current cleanup batch (fault isolation).
     */
    @Query(value = """
        SELECT o.order_id
        FROM public.orders o
        WHERE o.order_status = 'PENDING_CUSTOMER_CONFIRMATION'
          AND o.order_id NOT IN (:excludedOrderIds)
          AND (
               (o.confirmation_deadline IS NOT NULL AND o.confirmation_deadline <= :nowCutoff)
            OR (o.confirmation_deadline IS NULL AND o.created_at <= :legacyCutoff)
          )
        ORDER BY COALESCE(o.confirmation_deadline, o.created_at) ASC
        LIMIT 1
        FOR UPDATE SKIP LOCKED
    """, nativeQuery = true)
    Optional<UUID> findNextExpiredOrderIdSkipLockedExcluding(
            @Param("nowCutoff") OffsetDateTime nowCutoff,
            @Param("legacyCutoff") OffsetDateTime legacyCutoff,
            @Param("excludedOrderIds") Collection<UUID> excludedOrderIds
    );

    /**
     * Fallback pessimistic lock query for non-PostgreSQL databases (such as H2 in tests)
     * where SKIP LOCKED syntax is unsupported.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o.orderId
        FROM Order o
        WHERE o.orderStatus = com.varellion.store.order.entity.OrderStatus.PENDING_CUSTOMER_CONFIRMATION
          AND (
               (o.confirmationDeadline IS NOT NULL AND o.confirmationDeadline <= :nowCutoff)
            OR (o.confirmationDeadline IS NULL AND o.createdAt <= :legacyCutoff)
          )
        ORDER BY COALESCE(o.confirmationDeadline, o.createdAt) ASC
    """)
    List<UUID> findExpiredOrderIdsForUpdate(
            @Param("nowCutoff") OffsetDateTime nowCutoff,
            @Param("legacyCutoff") OffsetDateTime legacyCutoff,
            Pageable pageable
    );

    /**
     * Fallback pessimistic lock query excluding orders already attempted in the current run.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o.orderId
        FROM Order o
        WHERE o.orderStatus = com.varellion.store.order.entity.OrderStatus.PENDING_CUSTOMER_CONFIRMATION
          AND o.orderId NOT IN :excludedOrderIds
          AND (
               (o.confirmationDeadline IS NOT NULL AND o.confirmationDeadline <= :nowCutoff)
            OR (o.confirmationDeadline IS NULL AND o.createdAt <= :legacyCutoff)
          )
        ORDER BY COALESCE(o.confirmationDeadline, o.createdAt) ASC
    """)
    List<UUID> findExpiredOrderIdsForUpdateExcluding(
            @Param("nowCutoff") OffsetDateTime nowCutoff,
            @Param("legacyCutoff") OffsetDateTime legacyCutoff,
            @Param("excludedOrderIds") Collection<UUID> excludedOrderIds,
            Pageable pageable
    );

    Optional<Order> findByOrderNumberIgnoreCase(String orderNumber);

    Page<Order> findByCustomerUserIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.product WHERE o.customer.userId = :customerId AND LOWER(o.orderNumber) = LOWER(:orderNumber)")
    Optional<Order> findByCustomerUserIdAndOrderNumber(@Param("customerId") UUID customerId, @Param("orderNumber") String orderNumber);

    boolean existsByOrderNumberIgnoreCase(String orderNumber);

    @Query(value = "SELECT nextval('order_number_seq')", nativeQuery = true)
    Long getNextOrderNumberSequence();

    @Query("""
        SELECT o FROM Order o
        WHERE (:status IS NULL OR o.orderStatus = :status)
          AND (CAST(:search AS string) IS NULL OR (
               LOWER(o.orderNumber) LIKE CONCAT('%', LOWER(CAST(:search AS string)), '%') OR
               o.customerPhone LIKE CONCAT('%', CAST(:search AS string), '%') OR
               LOWER(o.customerName) LIKE CONCAT('%', LOWER(CAST(:search AS string)), '%')
          ))
    """)
    Page<Order> findAdminOrders(
            @Param("status") OrderStatus status,
            @Param("search") String search,
            Pageable pageable
    );

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.product WHERE o.orderId IN :orderIds")
    List<Order> findByOrderIdInWithItemsAndProducts(@Param("orderIds") Collection<UUID> orderIds);

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.statusHistory WHERE o.orderId IN :orderIds")
    List<Order> findByOrderIdInWithStatusHistory(@Param("orderIds") Collection<UUID> orderIds);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.orderStatus = com.varellion.store.order.entity.OrderStatus.DELIVERED")
    BigDecimal calculateTotalRevenue();

    @Query("""
        SELECT COALESCE(SUM(o.totalAmount), 0)
        FROM Order o
        WHERE o.orderStatus IN (
            com.varellion.store.order.entity.OrderStatus.PENDING_CUSTOMER_CONFIRMATION,
            com.varellion.store.order.entity.OrderStatus.CONFIRMED,
            com.varellion.store.order.entity.OrderStatus.PREPARING,
            com.varellion.store.order.entity.OrderStatus.SHIPPED,
            com.varellion.store.order.entity.OrderStatus.DELIVERY_FAILED
        )
    """)
    BigDecimal calculatePipelineRevenue();

    @Query("""
        SELECT COALESCE(SUM(o.totalAmount), 0)
        FROM Order o
        WHERE o.orderStatus NOT IN (
            com.varellion.store.order.entity.OrderStatus.CANCELLED,
            com.varellion.store.order.entity.OrderStatus.EXPIRED,
            com.varellion.store.order.entity.OrderStatus.RETURNED,
            com.varellion.store.order.entity.OrderStatus.EXCHANGED
        )
    """)
    BigDecimal calculateGrossOrderVolume();

    @Query("SELECT o.orderStatus, COUNT(o) FROM Order o GROUP BY o.orderStatus")
    List<Object[]> countOrdersGroupByStatus();

    @Query("""
        SELECT o FROM Order o
        WHERE o.createdAt >= :startDate
          AND o.orderStatus NOT IN (
              com.varellion.store.order.entity.OrderStatus.CANCELLED,
              com.varellion.store.order.entity.OrderStatus.EXPIRED,
              com.varellion.store.order.entity.OrderStatus.RETURNED,
              com.varellion.store.order.entity.OrderStatus.EXCHANGED
          )
        ORDER BY o.createdAt ASC
    """)
    List<Order> findOrdersForAnalytics(@Param("startDate") OffsetDateTime startDate);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.customer.userId = :customerId AND o.orderStatus NOT IN (com.varellion.store.order.entity.OrderStatus.CANCELLED, com.varellion.store.order.entity.OrderStatus.EXPIRED)")
    long countOrdersByCustomer(@Param("customerId") UUID customerId);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.customer.userId = :customerId AND o.orderStatus NOT IN (com.varellion.store.order.entity.OrderStatus.CANCELLED, com.varellion.store.order.entity.OrderStatus.EXPIRED)")
    BigDecimal calculateTotalSpentByCustomer(@Param("customerId") UUID customerId);

    @Query("""
        SELECT o.customer.userId, COUNT(o), COALESCE(SUM(o.totalAmount), 0)
        FROM Order o
        WHERE o.customer.userId IN :customerIds
          AND o.orderStatus NOT IN (
              com.varellion.store.order.entity.OrderStatus.CANCELLED,
              com.varellion.store.order.entity.OrderStatus.EXPIRED
          )
        GROUP BY o.customer.userId
    """)
    List<Object[]> aggregateCustomerOrderStats(@Param("customerIds") Collection<UUID> customerIds);
}
              