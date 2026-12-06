package com.varellion.store.admin.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * Historical sales analytics and timeline trend data for executive visualization.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesAnalyticsDto {

    private int periodDays;
    private BigDecimal totalPeriodRevenue;
    private BigDecimal totalPeriodPipelineVolume;
    private BigDecimal totalPeriodGrossVolume;
    private long totalPeriodOrders;
    private List<DailySalesPointDto> timeline;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailySalesPointDto {
        private String date; // YYYY-MM-DD
        private BigDecimal revenue;
        private BigDecimal pipelineVolume;
        private BigDecimal grossVolume;
        private long ordersCount;

        public DailySalesPointDto(String date, BigDecimal revenue, long ordersCount) {
            this.date = date;
            this.revenue = revenue;
            this.ordersCount = ordersCount;
            this.pipelineVolume = BigDecimal.ZERO;
            this.grossVolume = revenue != null ? revenue : BigDecimal.ZERO;
        }
    }
}
