package com.example.house_moving_service.modules.quotation.controller.management;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/management/bookings/{bookingId}/quotations")
@Slf4j
// Người khảo sát (STAFF), Điều phối, Admin. Ghi thẳng tên vai trò theo schema mới như API xem trước giá (M2),
// @StaffOnly không có STAFF nên vẫn khai báo riêng ở đây.
@PreAuthorize("hasAnyRole('STAFF', 'COORDINATOR', 'ADMIN')")
@Tag(name = "Management - Quotation", description = "Gửi và xem báo giá của đơn dành cho người khảo sát, Điều phối, Admin")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class ManagementQuotationController {

        private final QuoteService quoteService;

        @PostMapping
        @Operation(summary = "Gửi báo giá trọn gói",
                description = "Tính giá theo bảng giá hiện tại (km lấy từ lộ trình của đơn, gửi distanceKm để chốt lại) và lưu version mới ở SENT, "
                        + "hạn = bây giờ + quote_valid_hours nhưng trước giờ xe đi ít nhất min-lead-hours (sát hơn → 6009). Đơn NEW_PENDING_SURVEY → SURVEYED_PENDING_CONFIRM; "
                        + "đơn đã ở SURVEYED_PENDING_CONFIRM (báo giá lại trước khi cọc) giữ trạng thái, bản SENT / REJECTED cũ → SUPERSEDED. "
                        + "Đơn thuê xe chỉ báo giá lại được khi đang chờ cọc. Lần khảo sát mới nhất phải hoàn tất (5012). Giảm giá chỉ Điều phối / Admin. Lỗi tính giá trả mã 3xxx.")
        public ResponseEntity<ApiResponse<QuotationResponse>> createQuote(
                        @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
                        @Valid @RequestBody CreateQuoteRequest request,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                log.info("Management request to create quote for booking id: {} by user: {}", bookingId, userDetails.getId());
                QuotationResponse response = quoteService.createQuote(bookingId, request, userDetails.getId());
                return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Gửi báo giá thành công", response));
        }

        @GetMapping
        @Operation(summary = "Xem các phiên bản báo giá của đơn", description = "Mọi version, mới nhất trước, kèm các dòng.")
        public ResponseEntity<ApiResponse<List<QuotationResponse>>> getQuotations(
                        @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId) {
                return ResponseEntity.ok(ApiResponse.ok(quoteService.getQuotations(bookingId)));
        }

        @GetMapping("/{quotationId}")
        @Operation(summary = "Xem một phiên bản báo giá", description = "Báo giá không thuộc đơn → 6001.")
        public ResponseEntity<ApiResponse<QuotationResponse>> getQuotation(
                        @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
                        @Parameter(description = "ID báo giá", required = true) @PathVariable Integer quotationId) {
                return ResponseEntity.ok(ApiResponse.ok(quoteService.getQuotation(bookingId, quotationId)));
        }
}
