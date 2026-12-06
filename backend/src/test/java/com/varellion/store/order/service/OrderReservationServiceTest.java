package com.varellion.store.order.service;

import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.repository.InventoryMovementRepository;
import com.varellion.store.order.repository.OrderRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class OrderReservationServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private InventoryMovementRepository inventoryMovementRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private DataSource dataSource;

    @Mock
    private ObjectProvider<MeterRegistry> meterRegistryProvider;

    private OrderReservationService orderReservationService;

    @BeforeEach
    void setUp() {
        orderReservationService = new OrderReservationService(
                orderRepository,
                productRepository,
                inventoryMovementRepository,
                transactionManager,
                dataSource,
                meterRegistryProvider
        );
        ReflectionTestUtils.setField(orderReservationService, "reservationHours", 24);
        ReflectionTestUtils.setField(orderReservationService, "cleanupEnabled", true);
        ReflectionTestUtils.setField(orderReservationService, "cleanupBatchSize", 200);
    }

    @Test
    @DisplayName("calculateConfirmationDeadline uses default 24 hours in UTC")
    void calculateConfirmationDeadline_Default24Hours() {
        OffsetDateTime before = OffsetDateTime.now(ZoneOffset.UTC).plusHours(24);
        OffsetDateTime deadline = orderReservationService.calculateConfirmationDeadline();
        OffsetDateTime after = OffsetDateTime.now(ZoneOffset.UTC).plusHours(24);

        assertThat(deadline.getOffset()).isEqualTo(ZoneOffset.UTC);
        assertThat(deadline).isBetween(before.minusSeconds(1), after.plusSeconds(1));
    }

    @Test
    @DisplayName("calculateConfirmationDeadline respects custom varellion.store.reservation-hours")
    void calculateConfirmationDeadline_CustomReservationHours() {
        ReflectionTestUtils.setField(orderReservationService, "reservationHours", 12);

        OffsetDateTime nowUtc = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime deadline = orderReservationService.calculateConfirmationDeadline();

        long hoursDiff = Duration.between(nowUtc, deadline).toHours();
        assertThat(hoursDiff).isBetween(11L, 12L);
        assertThat(deadline).isAfter(nowUtc.plusHours(11).plusMinutes(59));
        assertThat(deadline).isBefore(nowUtc.plusHours(12).plusSeconds(5));
    }

    @Test
    @DisplayName("isReservationExpired treats deadline == now as expired and deadline + 1s as active")
    void isReservationExpired_BoundaryAtNowVsPlusOneSecond() {
        OffsetDateTime now = OffsetDateTime.of(2026, 12, 2, 12, 0, 0, 0, ZoneOffset.UTC);

        Order exactBoundaryOrder = Order.builder()
                .orderId(UUID.randomUUID())
                .orderStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION)
                .confirmationDeadline(now)
                .build();

        Order futureByOneSecondOrder = Order.builder()
                .orderId(UUID.randomUUID())
                .orderStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION)
                .confirmationDeadline(now.plusSeconds(1))
                .build();

        Order pastByOneSecondOrder = Order.builder()
                .orderId(UUID.randomUUID())
                .orderStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION)
                .confirmationDeadline(now.minusSeconds(1))
                .build();

        assertThat(orderReservationService.isReservationExpired(exactBoundaryOrder, now)).isTrue();
        assertThat(orderReservationService.isReservationExpired(futureByOneSecondOrder, now)).isFalse();
        assertThat(orderReservationService.isReservationExpired(pastByOneSecondOrder, now)).isTrue();
    }

    @Test
    @DisplayName("isReservationExpired returns false for null order, null deadline, or non-pending status")
    void isReservationExpired_NonPendingOrMissingDeadline() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        Order confirmedExpiredDeadline = Order.builder()
                .orderId(UUID.randomUUID())
                .orderStatus(OrderStatus.CONFIRMED)
                .confirmationDeadline(now.minusHours(5))
                .build();

        Order missingDeadline = Order.builder()
                .orderId(UUID.randomUUID())
                .orderStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION)
                .confirmationDeadline(null)
                .build();

        assertThat(orderReservationService.isReservationExpired(null, now)).isFalse();
        assertThat(orderReservationService.isReservationExpired(confirmedExpiredDeadline, now)).isFalse();
        assertThat(orderReservationService.isReservationExpired(missingDeadline, now)).isFalse();
    }

    @Test
    @DisplayName("runExpiredReservationCleanup skips execution when cleanupEnabled is false")
    void runExpiredReservationCleanup_Disabled_DoesNothing() {
        ReflectionTestUtils.setField(orderReservationService, "cleanupEnabled", false);

        orderReservationService.runExpiredReservationCleanup();

        verifyNoInteractions(orderRepository, productRepository, inventoryMovementRepository, transactionManager);
    }
}
