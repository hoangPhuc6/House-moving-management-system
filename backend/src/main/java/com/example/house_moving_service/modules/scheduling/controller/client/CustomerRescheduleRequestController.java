package com.example.house_moving_service.modules.scheduling.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.RescheduleRequestResponse;
import com.example.house_moving_service.modules.scheduling.service.RescheduleRequestService;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.security.access.CustomerOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/reschedule-requests")
@CustomerOnly
@RequiredArgsConstructor
@Tag(name = "Booking - Reschedule requests", description = "Khách xin đổi giờ chuyển hoặc lịch khảo sát, chờ Điều phối duyệt")
@SecurityRequirement(name = "bearerAuth")
public class CustomerRescheduleRequestController {

    private final RescheduleRequestService rescheduleRequestService;

    @GetMapping
    @Operation(summary = "Yêu cầu đổi lịch của đơn", description = "Mới nhất trước, kèm trạng thái và lý do từ chối nếu có.")
    public ResponseEntity<ApiResponse<List<RescheduleRequestResponse>>> list(
            @PathVariable Integer bookingId, @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.ok(rescheduleRequestService.getByBooking(bookingId, user.getId())));
    }

    @PostMapping("/moving")
    @Operation(
            summary = "Xin dời giờ chuyển nhà",
            description = "Từ lúc đặt tới trước khi xe chạy, giờ mới ở tương lai. Lịch cũ giữ nguyên tới khi Điều phối duyệt. "
                    + "Đang có yêu cầu dời giờ chuyển chưa xử lý → 409 (8026)."
    )
    public ResponseEntity<ApiResponse<RescheduleRequestResponse>> requestMoving(
            @PathVariable Integer bookingId,
            @Valid @RequestBody CustomerRescheduleMovingRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã gửi yêu cầu dời lịch",
                rescheduleRequestService.requestMoving(bookingId, request, user.getId())));
    }

    @PostMapping("/surveys/{surveyId}")
    @Operation(
            summary = "Xin đổi lịch hoặc hình thức khảo sát",
            description = "Khảo sát PENDING / ASSIGNED. surveyMethod trống = giữ hình thức cũ; VIDEO_CALL / ON_SITE bắt buộc ngày và "
                    + "khung giờ (trước ngày chuyển), PHOTO thì bỏ lịch hẹn. ON_SITE phải trong bán kính khảo sát tận nơi (4007). "
                    + "Đang có yêu cầu đổi khảo sát chưa xử lý → 409 (8026)."
    )
    public ResponseEntity<ApiResponse<RescheduleRequestResponse>> requestSurvey(
            @PathVariable Integer bookingId,
            @PathVariable Integer surveyId,
            @Valid @RequestBody CustomerRescheduleSurveyRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã gửi yêu cầu đổi lịch khảo sát",
                rescheduleRequestService.requestSurvey(bookingId, surveyId, request, user.getId())));
    }

    @DeleteMapping("/{requestId}")
    @Operation(summary = "Rút yêu cầu đổi lịch", description = "Chỉ khi Điều phối chưa xử lý, không thì 409 (8028).")
    public ResponseEntity<ApiResponse<RescheduleRequestResponse>> withdraw(
            @PathVariable Integer bookingId, @PathVariable Integer requestId, @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Đã rút yêu cầu",
                rescheduleRequestService.withdraw(bookingId, requestId, user.getId())));
    }
}
