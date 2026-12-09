package com.example.house_moving_service.modules.scheduling.controller.field;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateRevisionRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RecordItemConditionRequest;
import com.example.house_moving_service.modules.scheduling.service.FieldRevisionService;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.security.access.MoverOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/field/moving-schedules/{scheduleId}")
@MoverOnly
@RequiredArgsConstructor
@Tag(name = "Field - Revisions", description = "Leader chuyến đối chiếu đồ, ghi tình trạng, lập bản phát sinh tại điểm đi")
@SecurityRequirement(name = "bearerAuth")
public class FieldRevisionController {

    private final FieldRevisionService fieldRevisionService;

    @GetMapping("/items")
    @Operation(
            summary = "Xem danh sách đồ của chuyến",
            description = "Chỉ Leader của chuyến (403 mã 8004). Danh sách đồ của lần khảo sát đã nộp gần nhất, kèm tình "
                    + "trạng lúc bốc / sau khi giao đã ghi."
    )
    public ResponseEntity<ApiResponse<List<SurveyItemResponse>>> getItems(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(fieldRevisionService.getItems(scheduleId, userDetails.getId())));
    }

    @PatchMapping("/items/{itemId}/condition")
    @Operation(
            summary = "Ghi tình trạng một món đồ",
            description = "Chỉ Leader của chuyến. stage PICKUP ghi tình trạng lúc bốc, DROPOFF ghi sau khi giao; ghi đè "
                    + "lần trước, rỗng = xóa."
    )
    public ResponseEntity<ApiResponse<SurveyItemResponse>> recordCondition(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @Parameter(description = "ID món đồ", required = true) @PathVariable Integer itemId,
            @Valid @RequestBody RecordItemConditionRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã ghi tình trạng đồ",
                fieldRevisionService.recordCondition(scheduleId, itemId, request, userDetails.getId())));
    }

    @PostMapping("/revisions")
    @Operation(
            summary = "Lập bản phát sinh tại điểm đi",
            description = "Chỉ Leader của chuyến, khi đội chưa bắt đầu làm (field_stage NOT_STARTED / MATERIALS_PICKED, "
                    + "sai bước → 8002). Tính lại từ báo giá đang hiệu lực: giữ giá dòng cũ, giữ giảm giá và cọc. Tạo "
                    + "version mới SENT (không hạn), bản SENT cũ → SUPERSEDED; chờ khách chấp nhận. Đồ phát sinh thêm vào "
                    + "danh sách đồ kèm tình trạng lúc bốc. Còn bản phát sinh chưa được khách chấp nhận thì chưa bắt đầu "
                    + "chuyến được (8015)."
    )
    public ResponseEntity<ApiResponse<QuotationResponse>> createRevision(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @Valid @RequestBody CreateRevisionRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã gửi bản phát sinh cho khách",
                fieldRevisionService.createRevision(scheduleId, request, userDetails.getId())));
    }
}
