package com.example.house_moving_service.modules.survey.controller.field;

import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySlotCheckResponse;
import com.example.house_moving_service.modules.survey.enums.PhotoCategory;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.SurveyItemRequest;
import com.example.house_moving_service.modules.survey.dto.response.FieldSurveyResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySummaryResponse;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.service.FieldSurveyService;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import com.example.house_moving_service.modules.survey.service.SurveyMovingTimeService;
import com.example.house_moving_service.modules.survey.service.SurveyResourceAvailabilityService;
import com.example.house_moving_service.modules.survey.dto.response.ResourceAvailabilityResponse;
import com.example.house_moving_service.security.access.MoverOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/field/surveys")
@MoverOnly
@RequiredArgsConstructor
@Tag(name = "Field - Surveys", description = "Lịch khảo sát của nhân viên hiện trường (MOVER) được phân công")
@SecurityRequirement(name = "bearerAuth")
public class FieldSurveyController {

    private final FieldSurveyService fieldSurveyService;
    private final SurveyAttachmentService surveyAttachmentService;
    private final SurveyResourceAvailabilityService surveyResourceAvailabilityService;
    private final SurveyMovingTimeService surveyMovingTimeService;

    @GetMapping
    @Operation(
            summary = "Lịch khảo sát của tôi",
            description = "Mặc định từ hôm nay đến 7 ngày sau, tối đa 31 ngày mỗi lần; lọc thêm theo trạng thái. "
                    + "Sắp theo ngày rồi giờ bắt đầu."
    )
    public ResponseEntity<ApiResponse<List<SurveySummaryResponse>>> getMySurveys(
            @Parameter(description = "Từ ngày (yyyy-MM-dd), mặc định hôm nay")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Đến ngày (yyyy-MM-dd), mặc định từ ngày + 7")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) SurveyStatus status,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(fieldSurveyService.getMySurveys(userDetails.getId(), from, to, status)));
    }

    @GetMapping("/my-work")
    @Operation(
            summary = "Việc của tôi",
            description = "Mọi lần khảo sát đang được phân cho tôi (ASSIGNED), kể cả khảo sát qua ảnh không có ngày; phân lâu "
                    + "nhất trước. Mỗi dòng có số ảnh, giờ đi của đơn, cờ departureSoon (sắp tới giờ đi mà chưa nộp)."
    )
    public ResponseEntity<ApiResponse<List<SurveySummaryResponse>>> getMyWork(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(fieldSurveyService.getMyWork(userDetails.getId())));
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Chi tiết một lịch khảo sát của tôi",
            description = "Kèm liên hệ, lộ trình, ghi chú phân công và danh sách đồ của lần này. Lịch không phải của mình → 403."
    )
    public ResponseEntity<ApiResponse<FieldSurveyResponse>> getMySurvey(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(fieldSurveyService.getMySurvey(id, userDetails.getId())));
    }

    @GetMapping("/{id}/resource-availability")
    @Operation(
            summary = "Xem ngày còn xe và người",
            description = "Để thương lượng ngày chuyển với khách trước khi gửi báo giá. Mỗi ngày trong [from, to] xét khung "
                    + "[startTime, endTime) (vd 07:00, 17:00); không truyền giờ thì xét cả ngày. Trả số nhân viên hiện trường "
                    + "rảnh / tổng và số xe rảnh theo loại xe. from để trống = hôm nay, to để trống = from + 6 ngày, "
                    + "tối đa 14 ngày (sai → 400 mã 5010). Lịch không phải của mình → 403."
    )
    public ResponseEntity<ApiResponse<ResourceAvailabilityResponse>> getResourceAvailability(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime startTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime endTime,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(surveyResourceAvailabilityService.getAvailability(
                id, userDetails.getId(), from, to, startTime, endTime)));
    }

    @GetMapping("/{id}/slot-check")
    @Operation(
            summary = "Giờ khách chọn còn xe và người không",
            description = "Theo xe, số người và số giờ đang đề xuất. shortages rỗng = đủ. freeStartTimes: các giờ chẵn trong ngày "
                    + "date (mặc định ngày khách chọn) còn đủ. Đơn đã cọc chưa xếp đội cũng tính là đang giữ xe và người."
    )
    public ResponseEntity<ApiResponse<SurveySlotCheckResponse>> checkSlot(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Parameter(description = "ID loại xe, mỗi xe một lần: 1,1,2 = hai xe loại 1 và một xe loại 2")
            @RequestParam(required = false) List<Integer> vehicleTypeIds,
            @Parameter(description = "Số người đi, gồm tài xế") @RequestParam(defaultValue = "0") int workers,
            @RequestParam BigDecimal hours,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<Integer, Integer> vehicles = new LinkedHashMap<>();
        if (vehicleTypeIds != null) {
            vehicleTypeIds.forEach(typeId -> vehicles.merge(typeId, 1, Integer::sum));
        }
        return ResponseEntity.ok(ApiResponse.ok(surveyMovingTimeService.check(id, userDetails.getId(),
                new TripNeeds(vehicles, workers, hours), date)));
    }

    @PatchMapping("/{id}/moving-time")
    @Operation(
            summary = "Đổi giờ đi của đơn đang khảo sát",
            description = "Hỏi khách trước rồi mới đổi, bắt buộc ghi lý do. Chỉ khi lịch của mình đang ASSIGNED, tức chưa gửi báo giá. "
                    + "Giờ mới ở tương lai và sau ngày khảo sát đang hẹn (8007)."
    )
    public ResponseEntity<ApiResponse<CustomerRescheduleMovingResponse>> changeMovingTime(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Valid @RequestBody ManagementRescheduleBookingRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã đổi giờ đi",
                surveyMovingTimeService.changeMovingTime(id, userDetails.getId(), request)));
    }

    @PatchMapping("/{id}/fail")
    @Operation(
            summary = "Báo không khảo sát được",
            description = "Khách vắng, không liên lạc được, không vào được nhà... Lịch của mình đang ASSIGNED → CANCELLED, hệ thống "
                    + "tự tạo lần mới PENDING cho Điều phối hẹn lại, phân người. Lý do bắt buộc."
    )
    public ResponseEntity<ApiResponse<FieldSurveyResponse>> failSurvey(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Valid @RequestBody FailSurveyRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        FieldSurveyResponse response = fieldSurveyService.fail(id, request, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã ghi nhận không khảo sát được", response));
    }

    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Tải lên tệp đính kèm",
            description = "Lịch của mình, đang ASSIGNED. Ảnh jpg/png/webp/heic ≤ 10MB, video mp4/mov ≤ 50MB; "
                    + "tối đa 50 tệp mỗi lịch, trong đó tối đa 5 video. Field multipart: file (bắt buộc), "
                    + "category, subject, surveyItemId (tùy chọn). Món đồ không thuộc lịch → 404 (5020)."
    )
    public ResponseEntity<ApiResponse<SurveyAttachmentResponse>> uploadAttachment(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "Ảnh chụp cái gì: ROOMS, BIG, ACCESS, PARKING, OTHER (mặc định OTHER)")
            @RequestParam(value = "category", required = false) PhotoCategory category,
            @Parameter(description = "Mô tả ngắn, tối đa 255 ký tự, ví dụ \"Thang bộ - điểm đi\"")
            @RequestParam(value = "subject", required = false) String subject,
            @Parameter(description = "ID món đồ của lần khảo sát mà ảnh chụp; bỏ trống = ảnh chung")
            @RequestParam(value = "surveyItemId", required = false) Integer surveyItemId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        SurveyAttachmentResponse response = surveyAttachmentService.upload(id, file, new AttachmentUploadInfo(category, subject, surveyItemId),
                userDetails.getId(), false);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã tải lên tệp đính kèm", response));
    }

    @GetMapping("/{id}/attachments")
    @Operation(summary = "Danh sách tệp đính kèm", description = "accessUrl có hạn 15 phút, gọi lại để lấy URL mới.")
    public ResponseEntity<ApiResponse<List<SurveyAttachmentResponse>>> listAttachments(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(surveyAttachmentService.list(id, userDetails.getId(), false)));
    }

    @DeleteMapping("/{id}/attachments/{attachmentId}")
    @Operation(summary = "Xóa tệp đính kèm", description = "Chỉ tệp do mình tải lên, khi lịch chưa nộp (SUBMITTED).")
    public ResponseEntity<ApiResponse<Void>> deleteAttachment(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Parameter(description = "ID tệp đính kèm", required = true) @PathVariable Integer attachmentId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        surveyAttachmentService.delete(id, attachmentId, userDetails.getId(), false);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa tệp đính kèm"));
    }

    @PostMapping("/{id}/items")
    @Operation(summary = "Thêm đồ đạc", description = "Lịch của mình, đang ASSIGNED (đã nộp / đã hủy thì khóa). Không có giá: "
            + "báo giá lập sau từ danh sách này. Field: itemName, quantity (≥ 1), isFragile, disassemblyRequired, note.")
    public ResponseEntity<ApiResponse<SurveyItemResponse>> addItem(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Valid @RequestBody SurveyItemRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        SurveyItemResponse item = fieldSurveyService.addItem(id, request, userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã thêm đồ đạc", item));
    }

    @PutMapping("/{id}/items/{itemId}")
    @Operation(summary = "Sửa đồ đạc", description = "Ghi đè một món trong danh sách đồ của lịch; món không thuộc lịch → 404 (5020).")
    public ResponseEntity<ApiResponse<SurveyItemResponse>> updateItem(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Parameter(description = "ID dòng đồ đạc", required = true) @PathVariable Integer itemId,
            @Valid @RequestBody SurveyItemRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        SurveyItemResponse item = fieldSurveyService.updateItem(id, itemId, request, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật đồ đạc", item));
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @Operation(summary = "Xóa đồ đạc", description = "Xóa một món trong danh sách đồ của lịch; món không thuộc lịch → 404 (5020).")
    public ResponseEntity<ApiResponse<Void>> deleteItem(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Parameter(description = "ID dòng đồ đạc", required = true) @PathVariable Integer itemId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        fieldSurveyService.deleteItem(id, itemId, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã xóa đồ đạc"));
    }
}
