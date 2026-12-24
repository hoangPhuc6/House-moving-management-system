package com.example.house_moving_service.modules.survey.controller.client;

import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.enums.PhotoCategory;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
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
    private final SurveyAttachmentService surveyAttachmentService;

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
            summary = "Khách đổi hình thức / lịch hẹn khảo sát",
            description = "Khi khảo sát còn PENDING (chưa phân người). surveyMethod để trống = giữ hình thức cũ; VIDEO_CALL / ON_SITE "
                    + "bắt buộc ngày + khung giờ (ngày chưa qua, trước ngày chuyển nhà), PHOTO thì bỏ lịch hẹn. ON_SITE phải trong bán "
                    + "kính khảo sát tận nơi (4007). Đã phân người, hoặc khảo sát qua ảnh mà không đổi hình thức → 400 (5002). "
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

    @PostMapping(value = "/{bookingId}/surveys/{surveyId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Khách gửi ảnh / video khảo sát",
            description = "Cho khảo sát qua ảnh hoặc gọi video, khi khảo sát còn PENDING / ASSIGNED. Ảnh jpg/png/webp/heic "
                    + "≤ 10MB, video mp4/mov ≤ 50MB; tối đa 50 tệp mỗi lần khảo sát, trong đó tối đa 5 video. "
                    + "Field multipart: file (bắt buộc), category, subject, surveyItemId (tùy chọn). "
                    + "Khảo sát tận nơi / đã nộp → 400 (5002); đơn của người khác → 403."
    )
    public ResponseEntity<ApiResponse<SurveyAttachmentResponse>> uploadAttachment(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Parameter(description = "ID lần khảo sát", required = true) @PathVariable Integer surveyId,
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "Ảnh chụp cái gì: ROOMS, BIG, ACCESS, PARKING, OTHER (mặc định OTHER)")
            @RequestParam(value = "category", required = false) PhotoCategory category,
            @Parameter(description = "Mô tả ngắn, tối đa 255 ký tự, ví dụ \"Thang bộ - điểm đi\"")
            @RequestParam(value = "subject", required = false) String subject,
            @Parameter(description = "ID món đồ của lần khảo sát mà ảnh chụp; bỏ trống = ảnh chung")
            @RequestParam(value = "surveyItemId", required = false) Integer surveyItemId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        SurveyAttachmentResponse response = surveyAttachmentService.uploadForCustomer(bookingId, surveyId, file,
                new AttachmentUploadInfo(category, subject, surveyItemId), userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã gửi ảnh khảo sát", response));
    }

    @GetMapping("/{bookingId}/surveys/{surveyId}/attachments")
    @Operation(summary = "Ảnh / video khảo sát của đơn", description = "Mọi tệp của lần khảo sát (khách gửi và người khảo sát chụp). "
            + "accessUrl có hạn 15 phút, gọi lại để lấy URL mới. Đơn của người khác → 403.")
    public ResponseEntity<ApiResponse<List<SurveyAttachmentResponse>>> listAttachments(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Parameter(description = "ID lần khảo sát", required = true) @PathVariable Integer surveyId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(surveyAttachmentService.listForCustomer(bookingId, surveyId, userDetails.getId())));
    }

    @DeleteMapping("/{bookingId}/surveys/{surveyId}/attachments/{attachmentId}")
    @Operation(summary = "Khách xóa ảnh / video mình đã gửi", description = "Chỉ tệp do mình tải, khi khảo sát còn PENDING / ASSIGNED.")
    public ResponseEntity<ApiResponse<Void>> deleteAttachment(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Parameter(description = "ID lần khảo sát", required = true) @PathVariable Integer surveyId,
            @Parameter(description = "ID tệp đính kèm", required = true) @PathVariable Integer attachmentId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        surveyAttachmentService.deleteForCustomer(bookingId, surveyId, attachmentId, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã xóa tệp đính kèm"));
    }
}
