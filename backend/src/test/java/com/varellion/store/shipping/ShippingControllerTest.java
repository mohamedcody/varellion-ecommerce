package com.varellion.store.shipping;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
        locations = "classpath:application-test.properties",
        properties = "spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:}"
)
class ShippingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("GET /api/shipping-rates returns 200 without auth with 27 governorates and canonical tiers")
    void getShippingRates_ReturnsCanonicalCatalogWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/shipping-rates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.currency").value("EGP"))
                .andExpect(jsonPath("$.data.freeShippingThreshold").value(2500))
                .andExpect(jsonPath("$.data.defaultFallbackFee").value(60.0))
                .andExpect(jsonPath("$.data.zones", hasSize(5)))
                .andExpect(jsonPath("$.data.governorates", hasSize(27)))
                .andExpect(jsonPath("$.data.governorates[?(@.governorateEn == 'Cairo')].fee", contains(50.0)))
                .andExpect(jsonPath("$.data.governorates[?(@.governorateEn == 'Alexandria')].fee", contains(60.0)))
                .andExpect(jsonPath("$.data.governorates[?(@.governorateEn == 'Matrouh')].fee", contains(60.0)))
                .andExpect(jsonPath("$.data.governorates[?(@.governorateEn == 'Dakahlia')].fee", contains(65.0)))
                .andExpect(jsonPath("$.data.governorates[?(@.governorateEn == 'Minya')].fee", contains(75.0)))
                .andExpect(jsonPath("$.data.governorates[?(@.governorateEn == 'Aswan')].fee", contains(85.0)));
    }

    @Test
    @DisplayName("GET /api/shipping-rates/calculate returns exact tier fees below free shipping threshold")
    void calculateShipping_ReturnsAuthoritativeTierFees() throws Exception {
        mockMvc.perform(get("/api/shipping-rates/calculate")
                        .param("governorate", "القاهرة")
                        .param("subtotal", "1200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.shippingFee").value(50.0))
                .andExpect(jsonPath("$.data.freeShipping").value(false))
                .andExpect(jsonPath("$.data.estimatedDeliveryAr").value("1 - 2 يوم عمل (شحن سريع)"));

        mockMvc.perform(get("/api/shipping-rates/calculate")
                        .param("governorate", "مطروح")
                        .param("subtotal", "1200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shippingFee").value(60.0))
                .andExpect(jsonPath("$.data.freeShipping").value(false))
                .andExpect(jsonPath("$.data.estimatedDeliveryAr").value("3 - 5 أيام عمل (محافظات الصعيد والحدود)"));

        mockMvc.perform(get("/api/shipping-rates/calculate")
                        .param("governorate", "الدقهلية")
                        .param("subtotal", "1200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shippingFee").value(65.0))
                .andExpect(jsonPath("$.data.estimatedDeliveryAr").value("2 - 3 أيام عمل"));

        mockMvc.perform(get("/api/shipping-rates/calculate")
                        .param("governorate", "المنيا")
                        .param("subtotal", "1200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shippingFee").value(75.0));

        mockMvc.perform(get("/api/shipping-rates/calculate")
                        .param("governorate", "أسوان")
                        .param("subtotal", "1200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shippingFee").value(85.0));
    }

    @Test
    @DisplayName("GET /api/shipping-rates/calculate returns 0 shipping fee when subtotal >= 2500")
    void calculateShipping_ReturnsZeroWhenFreeShippingThresholdReached() throws Exception {
        mockMvc.perform(get("/api/shipping-rates/calculate")
                        .param("governorate", "أسوان")
                        .param("subtotal", "2500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.shippingFee").value(0))
                .andExpect(jsonPath("$.data.baseFee").value(85.0))
                .andExpect(jsonPath("$.data.freeShipping").value(true))
                .andExpect(jsonPath("$.data.freeShippingThreshold").value(2500))
                .andExpect(jsonPath("$.data.amountForFreeShipping").value(0));

        mockMvc.perform(get("/api/shipping-rates/calculate")
                        .param("governorate", "القاهرة")
                        .param("subtotal", "3200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shippingFee").value(0))
                .andExpect(jsonPath("$.data.freeShipping").value(true));
    }

    @Test
    @DisplayName("ShippingRateCatalog matches OrderService normalization, fee tiers, and delivery SLA rules")
    void shippingRateCatalog_MatchesOrderServiceRules() {
        assertThat(ShippingRateCatalog.calculateAuthoritativeShippingFee("القاهره", new BigDecimal("500")))
                .isEqualByComparingTo("50.00");
        assertThat(ShippingRateCatalog.calculateAuthoritativeShippingFee("Qalyubia", new BigDecimal("2499.99")))
                .isEqualByComparingTo("50.00");
        assertThat(ShippingRateCatalog.calculateAuthoritativeShippingFee("Matrouh", new BigDecimal("500")))
                .isEqualByComparingTo("60.00");
        assertThat(ShippingRateCatalog.calculateAuthoritativeShippingFee("المنصورة - الدقهلية", new BigDecimal("500")))
                .isEqualByComparingTo("65.00");
        assertThat(ShippingRateCatalog.calculateAuthoritativeShippingFee("بنى سويف", new BigDecimal("500")))
                .isEqualByComparingTo("75.00");
        assertThat(ShippingRateCatalog.calculateAuthoritativeShippingFee("أسوان", new BigDecimal("2500.00")))
                .isEqualByComparingTo("0");
        assertThat(ShippingRateCatalog.calculateAuthoritativeShippingFee("", new BigDecimal("500")))
                .isEqualByComparingTo("60.00");

        assertThat(ShippingRateCatalog.calculateEstimatedDelivery("القاهرة")).isEqualTo("1 - 2 يوم عمل (شحن سريع)");
        assertThat(ShippingRateCatalog.calculateEstimatedDelivery("القليوبية")).isEqualTo("2 - 3 أيام عمل");
        assertThat(ShippingRateCatalog.calculateEstimatedDelivery("الإسكندرية")).isEqualTo("2 - 3 أيام عمل");
        assertThat(ShippingRateCatalog.calculateEstimatedDelivery("مطروح")).isEqualTo("3 - 5 أيام عمل (محافظات الصعيد والحدود)");
        assertThat(ShippingRateCatalog.calculateEstimatedDelivery(null)).isEqualTo("2 - 3 أيام عمل");
    }
}
