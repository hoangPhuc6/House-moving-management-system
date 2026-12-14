package com.example.house_moving_service.modules.quotation.controller.field;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import com.example.house_moving_service.security.access.MoverOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Người khảo sát (STAFF) gửi báo giá sau khi đã thương lượng với khách. Vùng /management chỉ mở cho Điều phối và
 * Admin nên nhân viên gửi qua vùng /field; cùng hàm lập báo giá với phía Điều phối.
 */
@RestController
@RequestMapping("/api/v1/field/bookings/{bookingId}/quotations")
@MoverOnly
@Slf4j
@Tag(name = "Field - Quotation", description = "Người khảo sát gửi báo giá cho đơn mình khảo sát")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class FieldQuotationController {

    private final QuoteService quoteService;

    @PostMapping
    @Operation(summary = "Người khảo sát gửi báo giá trọn gói",
            description = "Chỉ người khảo sát của lần khảo sát mới nhất của đơn (khác → 403 mã 1006). Lần khảo sát đó "
                    + "phải đủ căn cứ (5012) và được chốt SUBMITTED cùng lúc, quotations.survey_id ghi theo lần đó. "
                    + "Đơn NEW_PENDING_SURVEY → SURVEYED_PENDING_CONFIRM; đã ở SURVEYED_PENDING_CONFIRM thì là báo giá lại. "
                    + "Nhân viên không được giảm tay (discountAmount > 0 → 403). Lỗi tính giá trả mã 3xxx.")
    public ResponseEntity<ApiResponse<QuotationResponse>> createQuote(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Valid @RequestBody CreateQuoteRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Surveyor {} sending quote for booking id: {}", userDetails.getId(), bookingId);
        QuotationResponse response = quoteService.createQuote(bookingId, request, userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Gửi báo giá thành công", response));
    }
}
