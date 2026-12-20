package com.varellion.store.order.service;

import com.varellion.store.common.exception.BusinessException;
import com.varellion.store.order.dto.OrderResponseDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdempotencyServiceTest {

    private IdempotencyService idempotencyService;

    @BeforeEach
    void setUp() {
        idempotencyService = new IdempotencyService();
    }

    @Test
    @DisplayName("Should execute action directly when Idempotency-Key is null or blank")
    void execute_WhenKeyIsNull_ShouldExecuteDirectly() {
        AtomicInteger invocationCount = new AtomicInteger(0);

        OrderResponseDto dto1 = idempotencyService.execute(null, () -> {
            invocationCount.incrementAndGet();
            return OrderResponseDto.builder().orderNumber("VAR-1").build();
        });

        OrderResponseDto dto2 = idempotencyService.execute("   ", () -> {
            invocationCount.incrementAndGet();
            return OrderResponseDto.builder().orderNumber("VAR-2").build();
        });

        assertThat(dto1.getOrderNumber()).isEqualTo("VAR-1");
        assertThat(dto2.getOrderNumber()).isEqualTo("VAR-2");
        assertThat(invocationCount.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should cache successful result and return cached object on duplicate key without re-invoking action")
    void execute_WhenKeyIsReused_ShouldReturnCachedResponse() {
        AtomicInteger invocationCount = new AtomicInteger(0);
        String key = "test-idempotency-key-123";

        OrderResponseDto result1 = idempotencyService.execute(key, () -> {
            invocationCount.incrementAndGet();
            return OrderResponseDto.builder()
                    .orderNumber("VAR-20261104-1001")
                    .totalAmount(new BigDecimal("1500.00"))
                    .build();
        });

        OrderResponseDto result2 = idempotencyService.execute(key, () -> {
            invocationCount.incrementAndGet();
            return OrderResponseDto.builder()
                    .orderNumber("VAR-DIFFERENT")
                    .build();
        });

        assertThat(result1.getOrderNumber()).isEqualTo("VAR-20261104-1001");
        assertThat(result2.getOrderNumber()).isEqualTo("VAR-20261104-1001");
        assertThat(result2.getTotalAmount()).isEqualTo(new BigDecimal("1500.00"));
        assertThat(invocationCount.get()).isEqualTo(1); // Crucial: executed only ONCE!
    }

    @Test
    @DisplayName("Should clean up in-flight lock when action throws exception so subsequent retry can succeed")
    void execute_WhenActionThrows_ShouldAllowSubsequentAttempt() {
        AtomicInteger invocationCount = new AtomicInteger(0);
        String key = "test-fail-retry-key";

        assertThatThrownBy(() -> idempotencyService.execute(key, () -> {
            invocationCount.incrementAndGet();
            throw new IllegalArgumentException("Stock unavailable");
        })).isInstanceOf(IllegalArgumentException.class);

        // Next call with same key should NOT be blocked by 409
        OrderResponseDto result = idempotencyService.execute(key, () -> {
            invocationCount.incrementAndGet();
            return OrderResponseDto.builder().orderNumber("VAR-RETRY-SUCCESS").build();
        });

        assertThat(result.getOrderNumber()).isEqualTo("VAR-RETRY-SUCCESS");
        assertThat(invocationCount.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("SEC: Same Idempotency-Key under different caller scopes MUST NOT leak cached order responses")
    void execute_WithDifferentScopes_ShouldIsolateCachedResponses() {
        AtomicInteger invocationCount = new AtomicInteger(0);
        String sharedKey = "shared-key-123";

        OrderResponseDto aliceOrder = idempotencyService.execute("user:alice", sharedKey, () -> {
            invocationCount.incrementAndGet();
            return OrderResponseDto.builder()
                    .orderNumber("VAR-ALICE-001")
                    .customerName("Alice")
                    .build();
        });

        OrderResponseDto bobOrder = idempotencyService.execute("user:bob", sharedKey, () -> {
            invocationCount.incrementAndGet();
            return OrderResponseDto.builder()
                    .orderNumber("VAR-BOB-001")
                    .customerName("Bob")
                    .build();
        });

        assertThat(aliceOrder.getOrderNumber()).isEqualTo("VAR-ALICE-001");
        assertThat(bobOrder.getOrderNumber()).isEqualTo("VAR-BOB-001");
        assertThat(invocationCount.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("SEC: Rejects excessively long Idempotency-Key headers with HTTP 400")
    void execute_WhenKeyExceedsMaxLength_ShouldThrowBadRequest() {
        String oversizedKey = "a".repeat(257);

        assertThatThrownBy(() -> idempotencyService.execute("user:alice", oversizedKey, () ->
                OrderResponseDto.builder().orderNumber("VAR-NEVER").build()
        ))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
    }
}
