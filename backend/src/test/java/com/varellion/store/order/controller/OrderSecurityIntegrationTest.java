package com.varellion.store.order.controller;

import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.entity.OrderStatus;
import com.varellion.store.order.service.OrderService;
import com.varellion.store.security.jwt.JwtService;
import com.varellion.store.security.service.CustomUserDetails;
import com.varellion.store.security.service.CustomUserDetailsService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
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

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource("classpath:application-test.properties")
class OrderSecurityIntegrationTest {

    private static final String TEST_JWT_SECRET =
            "varellion-test-secret-key-must-be-at-least-256-bits-long-for-testing-purposes";
    private static final String CUSTOMER_EMAIL = "customer@varellion.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private OrderService orderService;

    @MockBean
    private CustomUserDetailsService userDetailsService;

    private String validOrderPayload;
    private OrderResponseDto sampleResponse;
    private UserDetails customerDetails;

    @BeforeEach
    void setUp() {
        validOrderPayload = """
            {
              "customerName": "أحمد محمود",
              "customerPhone": "01012345678",
              "shippingGovernorate": "القاهرة",
              "shippingCityArea": "المعادي",
              "shippingDetailedAddress": "شارع 9، برج الصفا",
              "paymentMethod": "CASH_ON_DELIVERY",
              "items": [
                {
                  "productId": "%s",
                  "quantity": 1
                }
              ]
            }
        """.formatted(UUID.randomUUID());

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

        customerDetails = new CustomUserDetails(
                10L,
                CUSTOMER_EMAIL,
                "encoded-password",
                true,
                true,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    private String createExpiredAccessJwt(String subject) {
        SecretKey key = Keys.hmacShaKeyFor(TEST_JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(subject)
                .claim(JwtService.TOKEN_TYPE_CLAIM, JwtService.ACCESS_TOKEN_TYPE)
                .issuedAt(new Date(now - 3_600_000L))
                .expiration(new Date(now - 60_000L))
                .signWith(key)
                .compact();
    }

    @Test
    @DisplayName("POST /api/orders with expired JWT returns 401 Unauthorized and never calls OrderService")
    void postOrders_WithExpiredJwt_Returns401Unauthorized() throws Exception {
        String expiredJwt = createExpiredAccessJwt(CUSTOMER_EMAIL);

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + expiredJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validOrderPayload))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("POST /api/orders without Authorization header returns 401 Unauthorized and never calls OrderService")
    void postOrders_WithoutAuthHeader_Returns401Unauthorized() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validOrderPayload))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("POST /api/orders with valid JWT returns 201 Created and attaches authenticated username")
    void postOrders_WithValidJwt_Returns201CreatedAndAttachesUsername() throws Exception {
        when(userDetailsService.loadUserByUsername(CUSTOMER_EMAIL)).thenReturn(customerDetails);
        when(orderService.createOrder(eq(CUSTOMER_EMAIL), any())).thenReturn(sampleResponse);

        String validJwt = jwtService.generateToken(customerDetails);

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + validJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validOrderPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.orderNumber").value("VAR-20261201-0001"));

        verify(orderService).createOrder(eq(CUSTOMER_EMAIL), any());
    }

    @Test
    @DisplayName("POST /api/orders/guest without Authorization header returns 201 Created with null username")
    void postGuestOrders_WithoutAuthHeader_Returns201Created() throws Exception {
        when(orderService.createOrder(isNull(), any())).thenReturn(sampleResponse);

        mockMvc.perform(post("/api/orders/guest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validOrderPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.orderNumber").value("VAR-20261201-0001"));

        verify(orderService).createOrder(isNull(), any());
    }
}
