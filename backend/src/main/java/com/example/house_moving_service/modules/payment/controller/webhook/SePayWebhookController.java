package com.example.house_moving_service.modules.payment.controller.webhook;

import com.example.house_moving_service.modules.payment.dto.request.SePayWebhookRequest;
import com.example.house_moving_service.modules.payment.service.SePayWebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Webhook SePay (không cần đăng nhập, xác thực bằng API key). SePay cần nhận {"success": true} với HTTP 200, không thì
 * gửi lại; trả lỗi 5xx khi xử lý hỏng để SePay gửi lại, phiếu không bị ghi trùng nhờ transaction_code.
 */
@RestController
@RequestMapping("/api/v1/webhooks/sepay")
@Slf4j
@Tag(name = "Payment - Webhook", description = "Nhận thông báo chuyển khoản từ SePay")
@RequiredArgsConstructor
public class SePayWebhookController {

    private final SePayWebhookService webhookService;

    @PostMapping
    @Operation(summary = "SePay báo có giao dịch",
            description = "Header Authorization: Apikey <key>. Tiền vào có mã BK... trong nội dung thì ghi cọc: đủ điều kiện "
                    + "thì xác nhận luôn (báo giá ACCEPTED, đơn QUOTED_PENDING_SCHEDULE), thiếu thì cộng dồn chờ khách chuyển nốt, "
                    + "đơn không nhận cọc được thì lưu phiếu PENDING chờ Admin. "
                    + "Đơn đã bàn giao thì xác nhận luôn thanh toán cuối; đã thu đủ hoặc chưa mở thanh toán thì PENDING.")
    public ResponseEntity<Map<String, Object>> receive(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody SePayWebhookRequest request) {
        if (!webhookService.isAuthorized(authorization)) {
            log.warn("SePay webhook id: {} rejected: invalid API key", request.getId());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("success", false));
        }
        webhookService.handle(request);
        return ResponseEntity.ok(Map.of("success", true));
    }
}
