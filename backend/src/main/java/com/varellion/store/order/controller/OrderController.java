package com.varellion.store.order.controller;

import com.varellion.store.common.response.ApiResponse;
import com.varellion.store.order.dto.CreateOrderRequest;
import com.varellion.store.order.dto.OrderResponseDto;
import com.varellion.store.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST Controller for authenticated customer order operations (Order Creation, History, Details).
 */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final com.varellion.store.order.service.IdempotencyService idempotencyService;

    /**
     * Authoritative order creation endpoint strictly for authenticated customers with replay protection.
     * Guests must use {@code POST /api/orders/guest}.
     */
     @PostMapping
     @PreAuthorize("isAuthenticated()")
     public ResponseEntity<ApiResponse<OrderResponseDto>> createOrder(
                   @AuthenticationPrincipal UserDetails userDetails,
                   @RequestHeader (value = "Idempotency-Key" , required = false ) String idempotencyKey,
                   @Valid @RequestBody CreateOrderRequest request 
     ){
         if (userDetails == null) {
             throw new BadCredentialsException("Authentication is required to create a customer order");
         }
         String username = userDetails.getUsername();
         OrderResponseDto created = idempotencyService.execute(
             "user:" + username,
             idempotencyKey,
             () -> orderService.createOrder(username, request)
         );
         return ResponseEntity.status(HttpStatus.CREATED)
             .body(ApiResponse.success("تم تأكيد وتسجيل طلبك بنجاح", created));
     }

    /**
     * Explicit public guest order creation endpoint matching SecurityConfig.
     */
     @PostMapping("/guest")
     public ResponseEntity<ApiResponse<OrderResponseDto>> createGuestOrder(
                   @RequestHeader (value = "Idempotency-Key" , required = false ) String idempotencyKey,
                   @Valid @RequestBody CreateOrderRequest request 
     ){
         String guestScope = "guest:" + OrderService.normalizeEgyptianPhone(request.getCustomerPhone());
         OrderResponseDto created = idempotencyService.execute(
             guestScope,
             idempotencyKey,
             () -> orderService.createOrder(null, request)
         );
         return ResponseEntity.status(HttpStatus.CREATED)
             .body(ApiResponse.success("تم تأكيد وتسجيل طلبك بنجاح", created));
     }

    /**
     * Converts an unfulfilled order to Cash On Delivery (COD) following online payment failure.
     */
    @PostMapping("/convert-to-cod")
    public ResponseEntity<ApiResponse<OrderResponseDto>> convertToCod(
            @AuthenticationPrincipal UserDetails userDetails,
            @Valid @RequestBody com.varellion.store.order.dto.ConvertToCodRequest request
    ) {
        String username = userDetails != null ? userDetails.getUsername() : null;
        OrderResponseDto updated = orderService.convertToCashOnDelivery(username, request);
        return ResponseEntity.ok(ApiResponse.success("تم تحويل طريقة الدفع إلى الدفع عند الاستلام بنجاح", updated));
    }


    /**
     * Retrieves the authenticated customer's order history with pagination.
     */
    @GetMapping("/my-orders")
    public ResponseEntity<ApiResponse<List<OrderResponseDto>>> getMyOrders(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int limit
    ) {
        List<OrderResponseDto> orders = orderService.getCustomerOrders(userDetails.getUsername(), page, limit);
        return ResponseEntity.ok(ApiResponse.success(orders));
    }

    /**
     * Retrieves details of a specific order owned by the authenticated customer.
     */
    @GetMapping("/{orderNumber}")
    public ResponseEntity<ApiResponse<OrderResponseDto>> getOrderByNumber(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable String orderNumber
    ) {
        OrderResponseDto order = orderService.getCustomerOrderByNumber(userDetails.getUsername(), orderNumber);
        return ResponseEntity.ok(ApiResponse.success(order));
    }
}
