package com.varellion.store.order.service;

import com.varellion.store.catalog.entity.Product;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.order.entity.InventoryMovement;
import com.varellion.store.order.entity.InventoryMovementType;
import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderItem;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.entity.OrderStatusHistory;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Service managing inventory reservations, confirmation deadlines, and scheduled cleanup
 * for expired pending orders.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderReservationService {

    private static final int DEFAULT_BATCH_SIZE = 200;

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final PlatformTransactionManager transactionManager;
    private final DataSource dataSource;
    private final ObjectProvider<MeterRegistry> meterRegistryProvider;

    @Value("${varellion.store.reservation-hours:24}")
    private int reservationHours = 24;

    @Value("${varellion.store.reservation-cleanup-enabled:true}")
    private boolean cleanupEnabled = true;

    @Value("${varellion.store.reservation-cleanup-batch-size:200}")
    private int cleanupBatchSize = DEFAULT_BATCH_SIZE;

    private volatile Boolean postgresDatabase;

    /**
     * Summary of a single expired reservation cleanup execution.
     */
    public record CleanupResult(
            int expiredOrdersCount,
            int releasedUnitsCount,
            int failedOrdersCount,
            long durationMs
    ) {
    }

    /**
     * Calculates the UTC confirmation deadline for a newly created order
     * using {@code varellion.store.reservation-hours}.
     */
    public OffsetDateTime calculateConfirmationDeadline() {
        return OffsetDateTime.now(ZoneOffset.UTC).plusHours(reservationHours);
    }

    /**
     * Checks whether an order's reservation deadline has expired as of now (UTC).
     */
    public boolean isReservationExpired(Order order) {
        return isReservationExpired(order, OffsetDateTime.now(ZoneOffset.UTC));
    }

    /**
     * Checks whether an order's reservation deadline has expired at the given reference instant.
     */
    public boolean isReservationExpired(Order order, OffsetDateTime referenceNow) {
        if (order == null || order.getConfirmationDeadline() == null) {
            return false;
        }
        OffsetDateTime cutoff = referenceNow != null ? referenceNow : OffsetDateTime.now(ZoneOffset.UTC);
        return order.getOrderStatus() == OrderStatus.PENDING_CUSTOMER_CONFIRMATION
                && !order.getConfirmationDeadline().isAfter(cutoff);
    }

    /**
     * Scheduled job executed every 15 minutes (configurable) to expire unconfirmed
     * orders whose reservation window has elapsed.
     */
    @Scheduled(cron = "${varellion.store.reservation-cleanup-cron:0 */15 * * * *}")
    public void runExpiredReservationCleanup() {
        if (!cleanupEnabled) {
            log.debug("[OrderReservationService] Scheduled expired reservation cleanup is disabled.");
            return;
        }
        cancelExpiredReservations();
    }

    /**
     * Releases inventory reservations for expired {@code PENDING_CUSTOMER_CONFIRMATION}
     * orders using the configured batch size, isolating each order in its own short transaction.
     */
    public CleanupResult cancelExpiredReservations() {
        return cancelExpiredReservations(cleanupBatchSize);
    }

    /**
     * Processes up to {@code maxPerRun} expired pending orders, one short transaction per order.
     */
    public CleanupResult cancelExpiredReservations(int maxPerRun) {
        long startNanos = System.nanoTime();
        int effectiveMax = maxPerRun > 0 ? maxPerRun : DEFAULT_BATCH_SIZE;
        OffsetDateTime nowCutoff = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime legacyCutoff = nowCutoff.minusHours(reservationHours);

        // Resolve DB dialect once outside per-order transactions to avoid holding extra pool connections.
        boolean useSkipLocked = isPostgreSql();
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);

        int expiredOrdersCount = 0;
        int releasedUnitsCount = 0;
        int failedOrdersCount = 0;
        Set<UUID> excludedOrderIds = new HashSet<>();

        for (int i = 0; i < effectiveMax; i++) {
            AtomicReference<UUID> claimedOrderId = new AtomicReference<>();
            AtomicReference<String> claimedOrderNumber = new AtomicReference<>();

            try {
                OrderProcessOutcome outcome = txTemplate.execute(status ->
                        processNextExpiredOrder(
                                nowCutoff,
                                legacyCutoff,
                                useSkipLocked,
                                excludedOrderIds,
                                claimedOrderId,
                                claimedOrderNumber
                        )
                );

                if (outcome == null || outcome.status() == OutcomeStatus.NONE_AVAILABLE) {
                    break;
                }

                if (outcome.status() == OutcomeStatus.ALREADY_HANDLED) {
                    if (outcome.orderId() != null) {
                        excludedOrderIds.add(outcome.orderId());
                    }
                    continue;
                }

                expiredOrdersCount++;
                releasedUnitsCount += outcome.releasedUnits();
            } catch (Exception ex) {
                failedOrdersCount++;
                UUID failedId = claimedOrderId.get();
                String failedNumber = claimedOrderNumber.get();
                if (failedId == null) {
                    log.warn("[OrderReservationService] Failed while claiming next expired order; aborting current batch: {}",
                            ex.getMessage(), ex);
                    break;
                }
                excludedOrderIds.add(failedId);
                log.warn("[OrderReservationService] Failed to expire reservation for orderNumber={} (orderId={}): {}",
                        failedNumber != null ? failedNumber : "UNKNOWN", failedId, ex.getMessage(), ex);
            }
        }

        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        recordMetrics(expiredOrdersCount, releasedUnitsCount, failedOrdersCount);

        if (expiredOrdersCount == 0 && failedOrdersCount == 0) {
            log.debug("[OrderReservationService] Expired reservation cleanup completed: expiredOrders=0, releasedUnits=0, failedOrders=0, durationMs={}",
                    durationMs);
        } else {
            log.info("[OrderReservationService] Expired reservation cleanup completed: expiredOrders={}, releasedUnits={}, failedOrders={}, durationMs={}",
                    expiredOrdersCount, releasedUnitsCount, failedOrdersCount, durationMs);
        }

        return new CleanupResult(expiredOrdersCount, releasedUnitsCount, failedOrdersCount, durationMs);
    }

    private OrderProcessOutcome processNextExpiredOrder(
            OffsetDateTime nowCutoff,
            OffsetDateTime legacyCutoff,
            boolean useSkipLocked,
            Set<UUID> excludedOrderIds,
            AtomicReference<UUID> claimedOrderId,
            AtomicReference<String> claimedOrderNumber
    ) {
        Optional<UUID> nextId = claimNextExpiredOrderId(nowCutoff, legacyCutoff, useSkipLocked, excludedOrderIds);
        if (nextId.isEmpty()) {
            return OrderProcessOutcome.noneAvailable();
        }

        UUID orderId = nextId.get();
        claimedOrderId.set(orderId);

        Order order = orderRepository.findByIdWithDetails(orderId).orElse(null);
        if (order == null) {
            return OrderProcessOutcome.alreadyHandled(orderId);
        }

        claimedOrderNumber.set(order.getOrderNumber());

        // Re-verify status inside transaction to guard against concurrent confirmation/cancellation.
        if (order.getOrderStatus() != OrderStatus.PENDING_CUSTOMER_CONFIRMATION) {
            return OrderProcessOutcome.alreadyHandled(orderId);
        }

        // Aggregate quantities by productId in ascending UUID order for deadlock prevention.
        Map<UUID, Integer> productQuantities = new TreeMap<>();
        if (order.getItems() != null) {
            for (OrderItem item : order.getItems()) {
                if (item.getProduct() != null && item.getProduct().getProductId() != null) {
                    int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                    if (qty > 0) {
                        productQuantities.merge(item.getProduct().getProductId(), qty, Integer::sum);
                    }
                }
            }
        }

        int releasedUnits = 0;
        List<PendingExpiredMovement> pendingMovements = new ArrayList<>();

        for (Map.Entry<UUID, Integer> entry : productQuantities.entrySet()) {
            UUID prodId = entry.getKey();
            int qty = entry.getValue();

            Product product = productRepository.findByIdForUpdate(prodId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Product not found while expiring order " + order.getOrderNumber() + ": " + prodId));

            int currentReserved = product.getReservedQuantity() != null ? product.getReservedQuantity() : 0;
            int newReserved = Math.max(0, currentReserved - qty);
            int reservedDelta = newReserved - currentReserved;
            int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;

            product.setReservedQuantity(newReserved);
            productRepository.saveAndFlush(product);

            releasedUnits += Math.max(0, currentReserved - newReserved);
            pendingMovements.add(new PendingExpiredMovement(product, reservedDelta, currentStock, newReserved));
        }

        String expiryReason = String.format(
                "انتهت مهلة تأكيد الطلب تلقائياً (%d ساعة) — تم تحرير المخزون المحجوز",
                reservationHours
        );

        order.setOrderStatus(OrderStatus.EXPIRED);
        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(order)
                .previousStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION.name())
                .newStatus(OrderStatus.EXPIRED.name())
                .actorId(null)
                .reason(expiryReason)
                .build();

        if (order.getStatusHistory() == null) {
            order.setStatusHistory(new ArrayList<>());
        }
        order.getStatusHistory().add(history);

        Order savedOrder = orderRepository.save(order);

        for (PendingExpiredMovement pending : pendingMovements) {
            InventoryMovement movement = InventoryMovement.builder()
                    .product(pending.product())
                    .order(savedOrder)
                    .movementType(InventoryMovementType.RESERVATION_EXPIRED)
                    .quantityDelta(0)
                    .reservedDelta(pending.reservedDelta())
                    .stockAfter(pending.stockAfter())
                    .reservedAfter(pending.reservedAfter())
                    .actorId(null)
                    .reason(expiryReason + " (" + savedOrder.getOrderNumber() + ")")
                    .build();
            inventoryMovementRepository.save(movement);
        }

        return OrderProcessOutcome.expired(orderId, releasedUnits);
    }

    private Optional<UUID> claimNextExpiredOrderId(
            OffsetDateTime nowCutoff,
            OffsetDateTime legacyCutoff,
            boolean useSkipLocked,
            Set<UUID> excludedOrderIds
    ) {
        if (useSkipLocked) {
            if (excludedOrderIds.isEmpty()) {
                return orderRepository.findNextExpiredOrderIdSkipLocked(nowCutoff, legacyCutoff);
            }
            return orderRepository.findNextExpiredOrderIdSkipLockedExcluding(nowCutoff, legacyCutoff, excludedOrderIds);
        }

        List<UUID> ids = excludedOrderIds.isEmpty()
                ? orderRepository.findExpiredOrderIdsForUpdate(nowCutoff, legacyCutoff, PageRequest.of(0, 1))
                : orderRepository.findExpiredOrderIdsForUpdateExcluding(nowCutoff, legacyCutoff, excludedOrderIds, PageRequest.of(0, 1));
        return ids.isEmpty() ? Optional.empty() : Optional.of(ids.get(0));
    }

    private boolean isPostgreSql() {
        Boolean cached = this.postgresDatabase;
        if (cached != null) {
            return cached;
        }
        if (dataSource == null) {
            return false;
        }
        try (Connection connection = dataSource.getConnection()) {
            String productName = connection.getMetaData().getDatabaseProductName();
            boolean isPg = productName != null && productName.toLowerCase(Locale.ROOT).contains("postgres");
            this.postgresDatabase = isPg;
            return isPg;
        } catch (SQLException ex) {
            log.warn("[OrderReservationService] Unable to inspect database product name, falling back to JPQL pessimistic lock: {}",
                    ex.getMessage());
            return false;
        }
    }

    private void recordMetrics(int expiredOrdersCount, int releasedUnitsCount, int failedOrdersCount) {
        MeterRegistry registry = meterRegistryProvider != null ? meterRegistryProvider.getIfAvailable() : null;
        if (registry == null) {
            return;
        }
        if (expiredOrdersCount > 0) {
            registry.counter("varellion.orders.reservation.expired").increment(expiredOrdersCount);
        }
        if (releasedUnitsCount > 0) {
            registry.counter("varellion.orders.reservation.released_units").increment(releasedUnitsCount);
        }
        if (failedOrdersCount > 0) {
            registry.counter("varellion.orders.reservation.cleanup_failed").increment(failedOrdersCount);
        }
    }

    private enum OutcomeStatus {
        NONE_AVAILABLE,
        ALREADY_HANDLED,
        EXPIRED
    }

    private record OrderProcessOutcome(OutcomeStatus status, UUID orderId, int releasedUnits) {
        static OrderProcessOutcome noneAvailable() {
            return new OrderProcessOutcome(OutcomeStatus.NONE_AVAILABLE, null, 0);
        }

        static OrderProcessOutcome alreadyHandled(UUID orderId) {
            return new OrderProcessOutcome(OutcomeStatus.ALREADY_HANDLED, orderId, 0);
        }

        static OrderProcessOutcome expired(UUID orderId, int releasedUnits) {
            return new OrderProcessOutcome(OutcomeStatus.EXPIRED, orderId, releasedUnits);
        }
    }

    private record PendingExpiredMovement(
            Product product,
            int reservedDelta,
            int stockAfter,
            int reservedAfter
    ) {
    }
}
