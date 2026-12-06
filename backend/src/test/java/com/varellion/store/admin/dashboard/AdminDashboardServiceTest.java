package com.varellion.store.admin.dashboard;

import com.varellion.store.admin.dashboard.dto.DashboardSummaryDto;
import com.varellion.store.admin.dashboard.dto.SalesAnalyticsDto;
import com.varellion.store.admin.dashboard.service.AdminDashboardService;
import com.varellion.store.catalog.repository.ProductRepository;
import com.varellion.store.customer.repository.CustomerRepository;
import com.varellion.store.order.entity.Order;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.repository.OrderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDashboardServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private AdminDashboardService adminDashboardService;

    @Test
    @DisplayName("getSummary: Aggregates realized revenue separately from pipeline and gross order volume")
    void getSummary_Success() {
        when(orderRepository.calculateTotalRevenue()).thenReturn(new BigDecimal("125000.00"));
        when(orderRepository.calculatePipelineRevenue()).thenReturn(new BigDecimal("18500.00"));
        when(orderRepository.calculateGrossOrderVolume()).thenReturn(new BigDecimal("143500.00"));
        when(orderRepository.count()).thenReturn(45L);
        when(productRepository.countLowStockProducts(5)).thenReturn(3L);
        when(customerRepository.count()).thenReturn(28L);

        List<Object[]> statusRows = List.of(
                new Object[]{OrderStatus.PENDING_CUSTOMER_CONFIRMATION, 5L},
                new Object[]{OrderStatus.CONFIRMED, 4L},
                new Object[]{OrderStatus.PREPARING, 2L},
                new Object[]{OrderStatus.DELIVERED, 30L},
                new Object[]{OrderStatus.RETURNED, 2L},
                new Object[]{OrderStatus.EXCHANGED, 1L}
        );
        when(orderRepository.countOrdersGroupByStatus()).thenReturn(statusRows);

        DashboardSummaryDto summary = adminDashboardService.getSummary();

        assertThat(summary).isNotNull();
        assertThat(summary.getTotalRevenue()).isEqualByComparingTo("125000.00");
        assertThat(summary.getRealizedRevenue()).isEqualByComparingTo("125000.00");
        assertThat(summary.getPipelineRevenue()).isEqualByComparingTo("18500.00");
        assertThat(summary.getGrossOrderVolume()).isEqualByComparingTo("143500.00");
        assertThat(summary.getTotalOrders()).isEqualTo(45L);
        assertThat(summary.getPendingOrders()).isEqualTo(11L); // 5 + 4 + 2
        assertThat(summary.getDeliveredOrders()).isEqualTo(30L);
        assertThat(summary.getReturnedOrders()).isEqualTo(2L);
        assertThat(summary.getExchangedOrders()).isEqualTo(1L);
        assertThat(summary.getLowStockProductsCount()).isEqualTo(3L);
        assertThat(summary.getTotalCustomers()).isEqualTo(28L);
    }

    @Test
    @DisplayName("getSummary: Defaults null revenue metrics safely to zero")
    void getSummary_HandlesNullRepositoryMetrics() {
        when(orderRepository.calculateTotalRevenue()).thenReturn(null);
        when(orderRepository.calculatePipelineRevenue()).thenReturn(null);
        when(orderRepository.calculateGrossOrderVolume()).thenReturn(null);
        when(orderRepository.count()).thenReturn(0L);
        when(productRepository.countLowStockProducts(5)).thenReturn(0L);
        when(customerRepository.count()).thenReturn(0L);
        when(orderRepository.countOrdersGroupByStatus()).thenReturn(List.of());

        DashboardSummaryDto summary = adminDashboardService.getSummary();

        assertThat(summary.getTotalRevenue()).isEqualByComparingTo("0");
        assertThat(summary.getRealizedRevenue()).isEqualByComparingTo("0");
        assertThat(summary.getPipelineRevenue()).isEqualByComparingTo("0");
        assertThat(summary.getGrossOrderVolume()).isEqualByComparingTo("0");
        assertThat(summary.getReturnedOrders()).isZero();
        assertThat(summary.getExchangedOrders()).isZero();
    }

    @Test
    @DisplayName("getOrderStatusStats: Returns complete map containing every OrderStatus enum")
    void getOrderStatusStats_ContainsAllStatuses() {
        List<Object[]> statusRows = List.of(
                new Object[]{OrderStatus.CONFIRMED, 10L},
                new Object[]{OrderStatus.SHIPPED, 7L}
        );
        when(orderRepository.countOrdersGroupByStatus()).thenReturn(statusRows);

        Map<String, Long> stats = adminDashboardService.getOrderStatusStats();

        assertThat(stats).isNotNull();
        assertThat(stats.keySet()).contains(
                OrderStatus.PENDING_CUSTOMER_CONFIRMATION.name(),
                OrderStatus.CONFIRMED.name(),
                OrderStatus.PREPARING.name(),
                OrderStatus.SHIPPED.name(),
                OrderStatus.DELIVERED.name(),
                OrderStatus.CANCELLED.name(),
                OrderStatus.RETURNED.name(),
                OrderStatus.EXCHANGED.name()
        );
        assertThat(stats.get(OrderStatus.CONFIRMED.name())).isEqualTo(10L);
        assertThat(stats.get(OrderStatus.SHIPPED.name())).isEqualTo(7L);
        assertThat(stats.get(OrderStatus.CANCELLED.name())).isEqualTo(0L);
    }

    @Test
    @DisplayName("getSalesAnalytics: Constructs continuous timeline and aggregates realized revenue from DELIVERED orders")
    void getSalesAnalytics_BuildsContinuousTimeline() {
        OffsetDateTime now = OffsetDateTime.now();
        Order o1 = Order.builder()
                .orderStatus(OrderStatus.DELIVERED)
                .totalAmount(new BigDecimal("1500.00"))
                .createdAt(now)
                .build();
        Order o2 = Order.builder()
                .orderStatus(OrderStatus.DELIVERED)
                .totalAmount(new BigDecimal("2500.00"))
                .createdAt(now)
                .build();

        when(orderRepository.findOrdersForAnalytics(any())).thenReturn(List.of(o1, o2));

        SalesAnalyticsDto analytics = adminDashboardService.getSalesAnalytics(7);

        assertThat(analytics).isNotNull();
        assertThat(analytics.getPeriodDays()).isEqualTo(7);
        assertThat(analytics.getTimeline()).hasSize(7);
        assertThat(analytics.getTotalPeriodRevenue()).isEqualByComparingTo("4000.00");
        assertThat(analytics.getTotalPeriodPipelineVolume()).isEqualByComparingTo("0");
        assertThat(analytics.getTotalPeriodGrossVolume()).isEqualByComparingTo("4000.00");
        assertThat(analytics.getTotalPeriodOrders()).isEqualTo(2L);
    }

    @Test
    @DisplayName("getSalesAnalytics: Excludes pending, shipped, delivery_failed, cancelled, and returned from realized revenue while tracking pipeline/gross")
    void getSalesAnalytics_SeparatesRealizedFromPipelineAndExcludesNonRevenueStatuses() {
        OffsetDateTime now = OffsetDateTime.now();
        List<Order> mixedOrders = List.of(
                Order.builder().orderStatus(OrderStatus.DELIVERED).totalAmount(new BigDecimal("3000.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.PENDING_CUSTOMER_CONFIRMATION).totalAmount(new BigDecimal("500.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.CONFIRMED).totalAmount(new BigDecimal("250.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.PREPARING).totalAmount(new BigDecimal("150.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.SHIPPED).totalAmount(new BigDecimal("1000.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.DELIVERY_FAILED).totalAmount(new BigDecimal("400.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.CANCELLED).totalAmount(new BigDecimal("900.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.EXPIRED).totalAmount(new BigDecimal("700.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.RETURNED).totalAmount(new BigDecimal("800.00")).createdAt(now).build(),
                Order.builder().orderStatus(OrderStatus.EXCHANGED).totalAmount(new BigDecimal("600.00")).createdAt(now).build()
        );

        when(orderRepository.findOrdersForAnalytics(any())).thenReturn(mixedOrders);

        SalesAnalyticsDto analytics = adminDashboardService.getSalesAnalytics(7);

        // Only DELIVERED contributes to realized revenue
        assertThat(analytics.getTotalPeriodRevenue()).isEqualByComparingTo("3000.00");
        // Pipeline = 500 + 250 + 150 + 1000 + 400 = 2300.00
        assertThat(analytics.getTotalPeriodPipelineVolume()).isEqualByComparingTo("2300.00");
        // Gross = 3000 + 2300 = 5300.00 (CANCELLED/EXPIRED/RETURNED/EXCHANGED contribute 0)
        assertThat(analytics.getTotalPeriodGrossVolume()).isEqualByComparingTo("5300.00");
        assertThat(analytics.getTotalPeriodOrders()).isEqualTo(6L);

        SalesAnalyticsDto.DailySalesPointDto todayPoint = analytics.getTimeline().get(analytics.getTimeline().size() - 1);
        assertThat(todayPoint.getRevenue()).isEqualByComparingTo("3000.00");
        assertThat(todayPoint.getPipelineVolume()).isEqualByComparingTo("2300.00");
        assertThat(todayPoint.getGrossVolume()).isEqualByComparingTo("5300.00");
        assertThat(todayPoint.getOrdersCount()).isEqualTo(6L);
    }
}
