package com.varellion.store.order.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class OrderStatusTest {

    @Test
    @DisplayName("DELIVERED permits statutory 14-day return/exchange transitions only")
    void delivered_PermitsReturnAndExchangeOnly() {
        assertThat(OrderStatus.DELIVERED.canTransitionTo(OrderStatus.RETURNED)).isTrue();
        assertThat(OrderStatus.DELIVERED.canTransitionTo(OrderStatus.EXCHANGED)).isTrue();
        assertThat(OrderStatus.DELIVERED.canTransitionTo(null)).isFalse();

        Set<OrderStatus> disallowed = EnumSet.complementOf(
                EnumSet.of(OrderStatus.RETURNED, OrderStatus.EXCHANGED)
        );
        for (OrderStatus target : disallowed) {
            assertThat(OrderStatus.DELIVERED.canTransitionTo(target))
                    .as("DELIVERED -> %s should be disallowed", target)
                    .isFalse();
        }
    }

    @Test
    @DisplayName("Terminal statuses reject all outgoing transitions")
    void terminalStates_RejectAllTransitions() {
        Set<OrderStatus> terminalStates = EnumSet.of(
                OrderStatus.CANCELLED,
                OrderStatus.EXPIRED,
                OrderStatus.RETURNED,
                OrderStatus.EXCHANGED
        );

        for (OrderStatus terminal : terminalStates) {
            assertThat(terminal.canTransitionTo(null)).isFalse();
            for (OrderStatus target : OrderStatus.values()) {
                assertThat(terminal.canTransitionTo(target))
                        .as("%s -> %s should be disallowed", terminal, target)
                        .isFalse();
            }
        }
    }
}
