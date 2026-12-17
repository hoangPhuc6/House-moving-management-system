package com.example.house_moving_service.modules.booking.controller.management;

import com.example.house_moving_service.modules.booking.dto.request.BookingManagementFilterRequest;
import com.example.house_moving_service.modules.booking.dto.request.ManagementCancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.ReviewBookingRequest;
import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import com.example.house_moving_service.modules.booking.service.BookingManagementService;
import com.example.house_moving_service.security.access.StaffOnly;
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
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/management/bookings")
@Slf4j
@StaffOnly
@Tag(name = "Management - Bookings", description = "APIs quản lý và điều phối đơn hàng dành cho Quản trị viên & Điều phối viên")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class ManagementBookingController {

        private final BookingManagementService bookingManagementService;

        @GetMapping
        @Operation(summary = "Tìm kiếm và lọc danh sách đơn hàng toàn hệ thống", description = "Lọc kết hợp: status, serviceMode (FULL_PACKAGE / TRUCK_ONLY), bookingCode, customerName / customerPhone (tìm theo NGƯỜI LIÊN HỆ của đơn, không phải chủ tài khoản), fromDate / toDate (ngày tạo đơn), startFrom / startTo (giờ đi). Có phân trang. Mỗi dòng có tên, SĐT người liên hệ.")
        public ResponseEntity<ApiResponse<PageResponse<BookingSummaryResponse>>> searchBookings(
                        BookingManagementFilterRequest filter,
                        @PageableDefault(page = 0, size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
                log.info("Management search bookings request with pageable: {}", pageable);
                PageResponse<BookingSummaryResponse> response = bookingManagementService.searchAllBookings(filter,
                                pageable);
                return ResponseEntity.ok(ApiResponse.ok(response));
        }

        @GetMapping("/{id}")
        @Operation(summary = "Xem thông tin chi tiết một đơn hàng bất kỳ", description = "Đủ thông tin đơn (Admin, Điều phối xem mọi đơn): customerName = tên chủ tài khoản đặt đơn, contactName / contactPhone = người liên hệ; lộ trình, dịch vụ, xe (đơn thuê xe), giá chốt, thông tin hủy; toàn bộ nhật ký kèm tên người thao tác.")
        public ResponseEntity<ApiResponse<BookingDetailResponse>> getBookingDetail(
                        @Parameter(description = "Mã định danh ID của đơn hàng", required = true) @PathVariable Integer id) {
                log.info("Management request to get booking detail for id: {}", id);
                BookingDetailResponse response = bookingManagementService.getBookingDetailByManagement(id);
                return ResponseEntity.ok(ApiResponse.ok(response));
        }

        @PatchMapping("/{id}/cancel")
        @Operation(summary = "Điều phối / Admin hủy đơn", description = "Hủy được tới hết IN_TRANSIT (đã giao xong hoặc đã kết thúc → 400 mã 4002). Body: reason (bắt buộc), cause = CUSTOMER_REQUEST (mặc định, tính như khách tự hủy: đã cọc còn ≥ reschedule_lock_hours trước giờ đi → REFUND_FULL, dưới mốc → FORFEIT) | CUSTOMER_FAULT (khách khai sai không đồng ý giá mới → REFUND_PARTIAL; chỉ khi lần khảo sát đã chốt là PHOTO / VIDEO_CALL, khảo sát ON_SITE (công ty đo sai) hoặc đơn thuê xe / chưa có khảo sát đã chốt → 400 mã 4009) | COMPANY (công ty hủy → REFUND_FULL). Đơn chưa cọc thì cancel_mode trống. Tiền hoàn do phần thanh toán xử lý.")
        public ResponseEntity<ApiResponse<BookingDetailResponse>> cancelBooking(
                        @Parameter(description = "Mã định danh ID của đơn hàng cần hủy", required = true) @PathVariable Integer id,
                        @Valid @RequestBody ManagementCancelBookingRequest request,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                log.info("Management request to cancel booking id: {} by staff user: {}", id, userDetails.getId());
                BookingDetailResponse response = bookingManagementService.cancelBookingByManagement(id, request,
                                userDetails.getId());
                return ResponseEntity.ok(ApiResponse.success("Hủy đơn hàng thành công", response));
        }

        @PatchMapping("/{id}/review")
        @Operation(summary = "Điều phối duyệt / từ chối đơn chỉ thuê xe", description = "Chỉ đơn TRUCK_ONLY đang PENDING_REVIEW (khác → 400 mã 4002). APPROVE: Điều phối xác nhận khung giờ đó còn xe và người, đơn chuyển SURVEYED_PENDING_CONFIRM và hệ thống lập báo giá gửi khách (phần báo giá làm sau). REJECT: bắt buộc lý do (thiếu → 400 mã 1001), đơn chuyển CANCELLED, không có cancel_mode vì chưa cọc. Không sửa xe / người / giờ ở bước này.")
        public ResponseEntity<ApiResponse<BookingDetailResponse>> reviewBooking(
                        @Parameter(description = "Mã định danh ID của đơn thuê xe", required = true) @PathVariable Integer id,
                        @Valid @RequestBody ReviewBookingRequest request,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                log.info("Management request to review booking id: {} by staff user: {}", id, userDetails.getId());
                BookingDetailResponse response = bookingManagementService.reviewTruckOnlyBooking(id, request,
                                userDetails.getId());
                return ResponseEntity.ok(ApiResponse.success("Đã ghi nhận quyết định duyệt đơn", response));
        }
}
