package com.example.house_moving_service.modules.booking.controller.client;

import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.CreateBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.RouteCheckRequest;
import com.example.house_moving_service.modules.booking.dto.response.RouteCheckResponse;
import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import com.example.house_moving_service.modules.booking.service.BookingService;
import com.example.house_moving_service.security.access.CustomerOnly;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings")
@Slf4j
@CustomerOnly
@Tag(name = "Booking", description = "APIs quản lý đơn đặt dịch vụ chuyển nhà dành cho Khách hàng")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class BookingController {

        private final BookingService bookingService;

        @PostMapping("/route-check")
        @Operation(summary = "Kiểm lộ trình trước khi đặt đơn", description = "Chỉ đọc, không lưu gì. Nhận tọa độ điểm đi, điểm đến; trả km (điểm đi → điểm đến, bãi → điểm đi, bãi → điểm đến), cờ ngoài bán kính phục vụ (báo giá sẽ có phí ngoài vùng) và có được khảo sát tận nơi không (điểm đi trong bán kính khảo sát tận nơi). Giao diện gọi sau bước chọn địa điểm để khóa ô khảo sát tận nơi.")
        public ResponseEntity<ApiResponse<RouteCheckResponse>> checkRoute(
                        @Valid @RequestBody RouteCheckRequest request) {
                return ResponseEntity.ok(ApiResponse.ok(bookingService.checkRoute(request)));
        }

        @PostMapping
        @Operation(summary = "Đặt đơn trọn gói", description = "Gói FULL_PACKAGE: lộ trình (địa chỉ 2 cấp, tọa độ, loại nhà, tầng), tiện ích bổ sung khách muốn (chỉ nhóm PACKING, ASSEMBLY, không bắt buộc), hình thức + lịch khảo sát. Đơn ở NEW_PENDING_SURVEY, chưa có giá (báo giá lập sau khảo sát). Khảo sát tận nơi chỉ khi điểm đi trong bán kính khảo sát tận nơi.")
        public ResponseEntity<ApiResponse<BookingDetailResponse>> createBooking(
                        @Valid @RequestBody CreateBookingRequest request,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                log.info("REST request to create booking by user: {}", userDetails.getId());
                BookingDetailResponse response = bookingService.createBooking(request, userDetails.getId());
                return ResponseEntity.status(HttpStatus.CREATED)
                                .body(ApiResponse.success("Tạo đơn đặt chuyển nhà thành công", response));
        }

        @GetMapping
        @Operation(summary = "Xem danh sách lịch sử đơn hàng của khách hàng hiện tại", description = "Hỗ trợ phân trang và lọc theo trạng thái đơn hàng (NEW_PENDING_SURVEY, PENDING_REVIEW, SURVEYED_PENDING_CONFIRM, QUOTED_PENDING_SCHEDULE, ASSIGNED, IN_TRANSIT, PENDING_PAYMENT_OR_CLAIM, COMPLETED, CANCELLED, EXPIRED).")
        public ResponseEntity<ApiResponse<PageResponse<BookingSummaryResponse>>> getCustomerBookings(
                        @Parameter(description = "Lọc theo trạng thái đơn hàng (tùy chọn)") @RequestParam(required = false) BookingStatus status,
                        @PageableDefault(page = 0, size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                log.info("REST request to get bookings for user: {}, status: {}, pageable: {}", userDetails.getId(),
                                status, pageable);
                PageResponse<BookingSummaryResponse> response = bookingService.getCustomerBookings(userDetails.getId(),
                                status, pageable);
                return ResponseEntity.ok(ApiResponse.ok(response));
        }

        @GetMapping("/{id}")
        @Operation(summary = "Xem thông tin chi tiết một đơn hàng theo ID", description = "Tra cứu đầy đủ thông tin đơn hàng gồm lộ trình, dịch vụ khách yêu cầu và nhật ký đơn. Có cơ chế chống IDOR (chỉ chủ đơn mới được xem).")
        public ResponseEntity<ApiResponse<BookingDetailResponse>> getBookingById(
                        @Parameter(description = "Mã định danh ID của đơn hàng", required = true) @PathVariable Integer id,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                log.info("REST request to get booking detail id: {} for user: {}", id, userDetails.getId());
                BookingDetailResponse response = bookingService.getBookingById(id, userDetails.getId());
                return ResponseEntity.ok(ApiResponse.ok(response));
        }

        @PatchMapping("/{id}/cancel")
        @Operation(summary = "Khách hàng chủ động hủy đơn hàng", description = "Từ lúc đặt tới trước khi xe chạy, bắt buộc có lý do. Đã cọc: còn từ reschedule_lock_hours giờ trước giờ đi thì hoàn đủ cọc; dưới mốc đó thì mất cọc, trừ khi holdDeposit = true để bảo lưu cọc 3 tháng cho đơn sau.")
        public ResponseEntity<ApiResponse<BookingDetailResponse>> cancelBooking(
                        @Parameter(description = "Mã định danh ID của đơn hàng cần hủy", required = true) @PathVariable Integer id,
                        @Valid @RequestBody CancelBookingRequest request,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                log.info("REST request to cancel booking id: {} by user: {}", id, userDetails.getId());
                BookingDetailResponse response = bookingService.cancelBooking(id, request, userDetails.getId());
                return ResponseEntity.ok(ApiResponse.success("Hủy đơn hàng thành công", response));
        }
}
