package com.example.house_moving_service.modules.survey.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyTimeSlotResponse;
import com.example.house_moving_service.modules.survey.service.SurveyTimeSlotService;
import com.example.house_moving_service.security.access.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Khung giờ khảo sát cho khách chọn lúc đặt đơn trọn gói và lúc tự đổi lịch. Bản của Điều phối nằm dưới
 * /management nên khách gọi bị chặn; khách chỉ cần đọc khung giờ đang bật.
 */
@RestController
@RequestMapping("/api/v1/survey-time-slots")
@AuthenticatedUser
@RequiredArgsConstructor
@Tag(name = "Survey Time Slots", description = "Khung giờ khảo sát đang dùng, cho khách chọn khi đặt đơn hoặc đổi lịch")
@SecurityRequirement(name = "bearerAuth")
public class SurveyTimeSlotCatalogController {

    private final SurveyTimeSlotService surveyTimeSlotService;

    @GetMapping
    @Operation(summary = "Danh sách khung giờ khảo sát đang dùng", description = "Chỉ trả khung giờ đang bật, sắp theo giờ bắt đầu.")
    public ResponseEntity<ApiResponse<List<SurveyTimeSlotResponse>>> getActiveSlots() {
        return ResponseEntity.ok(ApiResponse.success(surveyTimeSlotService.getAll(true)));
    }
}
