package com.example.house_moving_service.modules.scheduling.controller.field;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.FieldMovingScheduleResponse;
import com.example.house_moving_service.modules.scheduling.service.FieldMovingScheduleService;
import com.example.house_moving_service.security.access.MoverOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/field/moving-schedules")
@MoverOnly
@RequiredArgsConstructor
@Tag(name = "Field - Moving schedules", description = "Nhân viên hiện trường xem các chuyến được phân công")
@SecurityRequirement(name = "bearerAuth")
public class FieldMovingScheduleController {

    private final FieldMovingScheduleService fieldMovingScheduleService;

    @GetMapping
    @Operation(
            summary = "Chuyến của tôi",
            description = "Các chuyến tôi đang được phân công (ASSIGNED), mới nhất trước: giờ hẹn, bước hiện trường, "
                    + "vai trò của tôi (DRIVER / LOADER), tôi có phải Leader không, biển số xe tôi lái."
    )
    public ResponseEntity<ApiResponse<List<FieldMovingScheduleResponse>>> getMySchedules(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(fieldMovingScheduleService.getMySchedules(userDetails.getId())));
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Chi tiết chuyến vận chuyển",
            description = "Lịch hẹn, thời gian thực tế, độ trễ (phút), bước hiện trường, liên hệ khách, tuyến đường, "
                    + "đội (vai trò, Leader, xe lái), xe và nhật ký. Không được phân công trên chuyến → 403."
    )
    public ResponseEntity<ApiResponse<FieldMovingScheduleResponse>> getDetail(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(fieldMovingScheduleService.getDetail(id, userDetails.getId())));
    }
}
