package com.varellion.store.admin.order.controller;

import com.varellion.store.admin.order.dto.CreateReturnReceiptRequest;
import com.varellion.store.admin.order.dto.ReturnReceiptDto;
import com.varellion.store.common.response.ApiResponse;
import com.varellion.store.order.service.ReturnReceiptService;
import com.varellion.store.security.entity.User;
import com.varellion.store.security.repository.UserRepository;
import com.varellion.store.security.service.CustomUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST Controller providing administrative endpoints for warehouse return receipts
 * and auditable post-shipment restocking. Protected strictly by ROLE_ADMIN.
 */
@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Validated
@Slf4j
public class AdminReturnReceiptController {

    private final ReturnReceiptService returnReceiptService;
    private final UserRepository userRepository;

    /**
     * Records a physical warehouse return receipt for an eligible order, restocking sellable
     * units and logging damaged units with database-backed Idempotency-Key protection.
     */
    @PostMapping("/{orderNumber}/return-receipt")
    public ResponseEntity<ApiResponse<ReturnReceiptDto>> createReturnReceipt(
            @PathVariable
            @Pattern(regexp = "^VAR-\\d{8}-\\d{4,}$", message = "صيغة رقم الطلب غير صحيحة")
            String orderNumber,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateReturnReceiptRequest request,
            @AuthenticationPrincipal UserDetails adminUser
    ) {
        Long actorId = resolveAdminActorId(adminUser);
        String actorUsername = (adminUser != null) ? adminUser.getUsername() : "SYSTEM";
        log.info("Admin [{}] submitting return receipt for order [{}] with Idempotency-Key [{}]",
                actorUsername, orderNumber, idempotencyKey);

        ReturnReceiptDto receipt = returnReceiptService.restockOrderItems(
                orderNumber,
                idempotencyKey,
                request,
                actorId
        );

        if (receipt.isIdempotentReplay()) {
            return ResponseEntity.ok(ApiResponse.success("تم استرجاع إيصال الاستلام المسجل مسبقاً بنجاح", receipt));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("تم تسجيل إيصال استلام المرتجع وتحديث المخزون بنجاح", receipt));
    }

    /**
     * Lists recorded warehouse return receipts for a given order.
     */
    @GetMapping("/{orderNumber}/return-receipts")
    public ResponseEntity<ApiResponse<List<ReturnReceiptDto>>> getReturnReceipts(
            @PathVariable
            @Pattern(regexp = "^VAR-\\d{8}-\\d{4,}$", message = "صيغة رقم الطلب غير صحيحة")
            String orderNumber
    ) {
        List<ReturnReceiptDto> receipts = returnReceiptService.getReturnReceiptsByOrderNumber(orderNumber);
        return ResponseEntity.ok(ApiResponse.success(receipts));
    }

    private Long resolveAdminActorId(UserDetails adminUser) {
        if (adminUser == null) {
            return null;
        }
        if (adminUser instanceof CustomUserDetails cud && cud.getId() != null) {
            return cud.getId();
        }
        return userRepository.findByUsername(adminUser.getUsername())
                .or(() -> userRepository.findByEmail(adminUser.getUsername()))
                .map(User::getId)
                .orElse(null);
    }
}
