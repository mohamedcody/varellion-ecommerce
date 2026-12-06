package com.varellion.store.order.controller;

import com.varellion.store.order.dto.CreateOrderRequest;
import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.service.OrderService;
import com.varellion.store.security.jwt.JwtService;
import com.varellion.store.security.service.CustomUserDetails;
import com.varellion.store.security.service.CustomUserDetailsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource("classpath:application-test.properties")
class OrderThrottleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private OrderService orderService;

    @MockBean
    private CustomUserDetailsService userDetailsService;

    private OrderResponseDto sampleResponse;
    private UUID sampleProductId;

    @BeforeEach
    void setUp() {
        sampleProductId = UUID.randomUUID();
        sampleResponse = OrderResponseDto.builder()
                .orderId(UUID.randomUUID())
                .orderNumber("VAR-20261201-0001")
                .customerName("أحمد محمود")
                .customerPhone("01012345678")
                .shippingGovernorate("القاهرة")
                .shippingCityArea("المعادي")
                .shippingDetailedAddress("شارع 9، برج الصفا")
                .currency("EGP")
                .subtotal(new BigDecimal("3450.00"))
                .discountTotal(BigDecimal.ZERO)
                .shippingFee(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("3450.00"))
                .orderStatus(OrderStatus.CONFIRMED)
                .statusDisplayAr("تم تأكيد الطلب بنجاح")
                .items(Collections.emptyList())
                .statusHistory(Collections.emptyList())
                .build();
    }

    private RequestPostProcessor withClientIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private String buildOrderPayload(String phone, String notes) {
        String notesJson = notes != null ? "\"customerNotes\": \"" + notes + "\"," : "";
        return """
                {
                  "customerName": "أحمد محمود",
                  "customerPhone": "%s",
                  "shippingGovernorate": "القاهرة",
                  "shippingCityArea": "المعادي",
                  "shippingDetailedAddress": "شارع 9، برج الصفا",
                  "paymentMethod": "CASH_ON_DELIVERY",
                  %s
                  "items": [
                    {
                      "productId": "%s",
                      "quantity": 1
                    }
                  ]
                }
                """.formatted(phone, notesJson, sampleProductId);
    }

    private UserDetails buildUserDetails(long id, String email) {
        return new CustomUserDetails(
                id,
                email,
                "encoded-password",
                true,
                true,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @Test
    @DisplayName("SEC-04: POST /api/orders/guest 6th request from same IP returns 429 with Retry-After")
    void postGuestOrder_SixthRequestFromSameIp_Returns429WithRetryAfter() throws Exception {
        when(orderService.createOrder(isNull(), any(CreateOrderRequest.class))).thenReturn(sampleResponse);
        String clientIp = "203.0.113.201";

        for (int i = 1; i <= 5; i++) {
            String distinctPhone = String.format("0107000000%d", i);
            mockMvc.perform(post("/api/orders/guest")
                            .with(withClientIp(clientIp))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(buildOrderPayload(distinctPhone, null)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true));
        }

        mockMvc.perform(post("/api/orders/guest")
                        .with(withClientIp(clientIp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildOrderPayload("01070000006", null)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", notNullValue()))
                .andExpect(header().string("X-RateLimit-Limit", "5"))
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"))
                .andExpect(jsonPath("$.path").value("/api/orders/guest"));

        verify(orderService, times(5)).createOrder(isNull(), any(CreateOrderRequest.class));
    }

    @Test
    @DisplayName("SEC-04: POST /api/orders/guest from rotating IPs with same normalized Egyptian phone returns 429 on 4th request")
    void postGuestOrder_RotatingIpsSameNormalizedPhone_FourthRequestReturns429() throws Exception {
        when(orderService.createOrder(isNull(), any(CreateOrderRequest.class))).thenReturn(sampleResponse);

        String[] phoneVariants = {"01088881111", "+201088881111", "00201088881111"};
        for (int i = 0; i < phoneVariants.length; i++) {
            String rotatingIp = "203.0.113.21" + (i + 1);
            mockMvc.perform(post("/api/orders/guest")
                            .with(withClientIp(rotatingIp))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(buildOrderPayload(phoneVariants[i], null)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true));
        }

        // 4th request from a brand-new IP using another representation of the same phone -> 429
        mockMvc.perform(post("/api/orders/guest")
                        .with(withClientIp("203.0.113.219"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildOrderPayload("01088881111", null)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", notNullValue()))
                .andExpect(header().string("X-RateLimit-Limit", "3"))
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"))
                .andExpect(jsonPath("$.path").value("/api/orders/guest"));

        verify(orderService, times(3)).createOrder(isNull(), any(CreateOrderRequest.class));
    }

    @Test
    @DisplayName("SEC-04: POST /api/orders authenticated user 6th request returns 429 while second user on same CGNAT IP gets 201")
    void postAuthenticatedOrder_SixthRequestReturns429_WhileSecondUserOnSameCgnatIpSucceeds() throws Exception {
        String cgnatIp = "197.55.20.10";
        String userAEmail = "cgnat-user-a@varellion.com";
        String userBEmail = "cgnat-user-b@varellion.com";

        UserDetails userA = buildUserDetails(101L, userAEmail);
        UserDetails userB = buildUserDetails(102L, userBEmail);
        when(userDetailsService.loadUserByUsername(userAEmail)).thenReturn(userA);
        when(userDetailsService.loadUserByUsername(userBEmail)).thenReturn(userB);
        when(orderService.createOrder(eq(userAEmail), any(CreateOrderRequest.class))).thenReturn(sampleResponse);
        when(orderService.createOrder(eq(userBEmail), any(CreateOrderRequest.class))).thenReturn(sampleResponse);

        String jwtA = jwtService.generateToken(userA);
        String jwtB = jwtService.generateToken(userB);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/orders")
                            .with(withClientIp(cgnatIp))
                            .header("Authorization", "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(buildOrderPayload("01091111111", null)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true));
        }

        // 6th request by User A is blocked at per-user limit (5)
        mockMvc.perform(post("/api/orders")
                        .with(withClientIp(cgnatIp))
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildOrderPayload("01091111111", null)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", notNullValue()))
                .andExpect(header().string("X-RateLimit-Limit", "5"))
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.path").value("/api/orders"));

        // Second authenticated user sharing the same CGNAT IP succeeds (IP limit is 15)
        mockMvc.perform(post("/api/orders")
                        .with(withClientIp(cgnatIp))
                        .header("Authorization", "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildOrderPayload("01092222222", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        verify(orderService, times(5)).createOrder(eq(userAEmail), any(CreateOrderRequest.class));
        verify(orderService, times(1)).createOrder(eq(userBEmail), any(CreateOrderRequest.class));
    }

    @Test
    @DisplayName("SEC-04: POST /api/orders/convert-to-cod 11th request returns 429 with Retry-After")
    void postConvertToCod_EleventhRequestFromSameIp_Returns429() throws Exception {
        when(orderService.convertToCashOnDelivery(isNull(), any())).thenReturn(sampleResponse);
        String clientIp = "203.0.113.230";
        String codPayload = """
                {
                  "orderNumber": "VAR-20261201-0001",
                  "phone": "01099990001"
                }
                """;

        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/orders/convert-to-cod")
                            .with(withClientIp(clientIp))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(codPayload))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        mockMvc.perform(post("/api/orders/convert-to-cod")
                        .with(withClientIp(clientIp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codPayload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", notNullValue()))
                .andExpect(header().string("X-RateLimit-Limit", "10"))
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"))
                .andExpect(jsonPath("$.path").value("/api/orders/convert-to-cod"));

        verify(orderService, times(10)).convertToCashOnDelivery(isNull(), any());
    }

    @Test
    @DisplayName("SEC-04: GET /api/orders/my-orders and GET /api/orders/{orderNumber} are not blocked by checkout limits")
    void getMyOrders_IsNotBlockedByCheckoutLimits() throws Exception {
        String clientIp = "203.0.113.240";
        String readerEmail = "reader-user@varellion.com";
        UserDetails readerDetails = buildUserDetails(103L, readerEmail);

        when(userDetailsService.loadUserByUsername(readerEmail)).thenReturn(readerDetails);
        when(orderService.createOrder(eq(readerEmail), any(CreateOrderRequest.class))).thenReturn(sampleResponse);
        when(orderService.getCustomerOrders(eq(readerEmail), eq(0), eq(10))).thenReturn(List.of(sampleResponse));
        when(orderService.getCustomerOrderByNumber(eq(readerEmail), eq("VAR-20261201-0001"))).thenReturn(sampleResponse);

        String jwt = jwtService.generateToken(readerDetails);

        // Exhaust authenticated checkout limit on this user/IP
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/orders")
                            .with(withClientIp(clientIp))
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(buildOrderPayload("01093333333", null)))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/orders")
                        .with(withClientIp(clientIp))
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildOrderPayload("01093333333", null)))
                .andExpect(status().isTooManyRequests());

        // Read endpoints on the same IP and user must remain completely unaffected
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(get("/api/orders/my-orders")
                            .with(withClientIp(clientIp))
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        mockMvc.perform(get("/api/orders/VAR-20261201-0001")
                        .with(withClientIp(clientIp))
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("SEC-04: POST /api/orders/guest with >64KB payload passes through intact without OOM")
    void postGuestOrder_OversizedBody_PassesThroughToControllerIntact() throws Exception {
        when(orderService.createOrder(isNull(), any(CreateOrderRequest.class))).thenReturn(sampleResponse);
        String largeNotes = "A".repeat(70_000);

        mockMvc.perform(post("/api/orders/guest")
                        .with(withClientIp("203.0.113.250"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildOrderPayload("01077776666", largeNotes)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        verify(orderService).createOrder(
                isNull(),
                argThat(req -> req.getCustomerNotes() != null && req.getCustomerNotes().length() == 70_000)
        );
    }
}
