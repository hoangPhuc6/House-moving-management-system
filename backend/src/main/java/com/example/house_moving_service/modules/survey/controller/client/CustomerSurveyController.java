package com.example.house_moving_service.modules.survey.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.service.CustomerSurveyService;
import com.example.house_moving_service.security.access.CustomerOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


@RestController
@RequestMapping("/api/v1/bookings")
@CustomerOnly
@RequiredArgsConstructor
@Tag(name = "Booking - Surveys", description = "Khách hàng xem và đổi lịch khảo sát của đơn mình")
@SecurityRequirement(name = "bearerAuth")
public class CustomerSurveyController {

    private final CustomerSurveyService customerSurveyService;

    @GetMapping("/{bookingId}/surveys")
    @Operation(
            summary = "Lịch khảo sát của đơn hàng",
            description = "Mọi lần khảo sát của đơn, mới nhất trước: ngày, khung giờ, nhân viên khảo sát, trạng thái. "
                    + "Chưa phân người thì khách tự đổi lịch được (PATCH .../reschedule). Đơn không phải của mình → 403."
    )
    public ResponseEntity<ApiResponse<List<CustomerSurveyResponse>>> getSurveys(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(customerSurveyService.getByBooking(bookingId, userDetails.getId())));
    }

    @PatchMapping("/{bookingId}/surveys/{surveyId}/reschedule")
    @Operation(
            summary = "Khách đổi lịch hẹn khảo sát",
            description = "Đổi ngày và khung giờ khi khảo sát còn PENDING (chưa phân người) và hình thức là VIDEO_CALL "
                    + "hoặc ON_SITE; không đổi được hình thức. Ngày chưa qua, trước ngày chuyển nhà, khung giờ đang dùng. "
                    + "Đã phân người hoặc khảo sát qua ảnh → 400 (5002), liên hệ điều phối viên. "
                    + "Đơn không phải của mình → 403; khảo sát không thuộc đơn → 404."
    )
    public ResponseEntity<ApiResponse<CustomerSurveyResponse>> reschedule(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Parameter(description = "ID lần khảo sát", required = true) @PathVariable Integer surveyId,
            @Valid @RequestBody CustomerRescheduleSurveyRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(
                customerSurveyService.reschedule(bookingId, surveyId, request, userDetails.getId())));
    }
}
