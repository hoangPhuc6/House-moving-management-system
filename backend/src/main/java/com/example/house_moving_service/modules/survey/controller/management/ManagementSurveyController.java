package com.example.house_moving_service.modules.survey.controller.management;

import com.example.house_moving_service.modules.survey.dto.request.UnassignSurveyorRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyorOptionResponse;
import com.example.house_moving_service.modules.survey.enums.PhotoCategory;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.survey.dto.request.AssignSurveyStaffRequest;
import com.example.house_moving_service.modules.survey.dto.request.CancelSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.CreateSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.RescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.ResurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.SurveyFilterRequest;
import com.example.house_moving_service.modules.survey.dto.response.StaffAvailabilityResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyDetailResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySummaryResponse;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import com.example.house_moving_service.modules.survey.service.SurveyManagementService;
import com.example.house_moving_service.modules.survey.service.SurveyQueryService;
import com.example.house_moving_service.security.access.StaffOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/management")
@Slf4j
@StaffOnly
@RequiredArgsConstructor
@Tag(name = "Management - Surveys", description = "Điều phối lịch khảo sát dành cho Quản trị viên & Điều phối viên")
@SecurityRequirement(name = "bearerAuth")
public class ManagementSurveyController {

    private final SurveyQueryService surveyQueryService;
    private final SurveyManagementService surveyManagementService;
    private final SurveyAttachmentService surveyAttachmentService;

    @PostMapping("/surveys")
    @Operation(
            summary = "Tạo lịch khảo sát cho đơn hàng",
            description = "Trường hợp đặc biệt (lần khảo sát đầu tự tạo lúc khách đặt đơn). Đơn phải NEW_PENDING_SURVEY và chưa có "
                    + "lần khảo sát đang mở. Ngày, khung giờ, người có thể để trống và xếp sau; có người thì ASSIGNED, chưa có thì PENDING."
    )
    public ResponseEntity<ApiResponse<SurveyDetailResponse>> createSurvey(
            @Valid @RequestBody CreateSurveyRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Management request to create survey for booking id: {} by user id: {}", request.getBookingId(), userDetails.getId());
        SurveyDetailResponse response = surveyManagementService.create(request, userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tạo lịch khảo sát thành công", response));
    }

    @PatchMapping("/surveys/{id}/assign")
    @Operation(
            summary = "Phân công / đổi người khảo sát",
            description = "Lần khảo sát PENDING / ASSIGNED. Ngày và khung giờ giữ nguyên; có ngày + khung giờ thì kiểm người mới không "
                    + "trùng lịch khảo sát khác, không bận chuyến vận chuyển. Ghi người phân, giờ phân, note → assign_note; "
                    + "lần khảo sát thành ASSIGNED. Người không phải nhân viên khảo sát → 400 (5005)."
    )
    public ResponseEntity<ApiResponse<SurveyDetailResponse>> assignStaff(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Valid @RequestBody AssignSurveyStaffRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Management request to assign staff {} to survey id: {} by user id: {}", request.getStaffId(), id, userDetails.getId());
        SurveyDetailResponse response = surveyManagementService.assign(id, request, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Phân công nhân viên khảo sát thành công", response));
    }

    @PatchMapping("/surveys/{id}/unassign")
    @Operation(
            summary = "Gỡ người khảo sát",
            description = "Lần khảo sát ASSIGNED → PENDING, ngày và khung giờ giữ nguyên, phân người khác sau. Lý do không bắt buộc "
                    + "(body có thể để trống). Trạng thái khác → 400 (5002)."
    )
    public ResponseEntity<ApiResponse<SurveyDetailResponse>> unassignStaff(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Valid @RequestBody(required = false) UnassignSurveyorRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Management request to unassign staff from survey id: {} by user id: {}", id, userDetails.getId());
        SurveyDetailResponse response = surveyManagementService.unassign(id, request, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã gỡ người khảo sát", response));
    }

    @PatchMapping("/surveys/{id}/reschedule")
    @Operation(
            summary = "Đổi lịch, hình thức, người khảo sát",
            description = "Lần khảo sát PENDING / ASSIGNED. Ngày + khung giờ bắt buộc khi hình thức (sau khi đổi) là VIDEO_CALL / "
                    + "ON_SITE; đổi sang PHOTO thì bỏ ngày, khung giờ. Đổi sang ON_SITE phải trong bán kính khảo sát tận nơi (4007). "
                    + "staffId / surveyMethod để trống thì giữ như cũ. Bắt buộc có lý do; nhật ký đơn ghi lịch cũ → mới."
    )
    public ResponseEntity<ApiResponse<SurveyDetailResponse>> rescheduleSurvey(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Valid @RequestBody RescheduleSurveyRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Management request to reschedule survey id: {} by user id: {}", id, userDetails.getId());
        SurveyDetailResponse response = surveyManagementService.reschedule(id, request, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đổi lịch khảo sát thành công", response));
    }

    @PatchMapping("/surveys/{id}/cancel")
    @Operation(
            summary = "Hủy lần khảo sát",
            description = "Lần khảo sát PENDING / ASSIGNED không cần nữa (xếp nhầm...). Khách vắng / không làm được thì dùng API báo "
                    + "thất bại (tự tạo lần mới). Không đổi trạng thái đơn; tạo lần mới sau nếu cần."
    )
    public ResponseEntity<ApiResponse<SurveyDetailResponse>> cancelSurvey(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Valid @RequestBody CancelSurveyRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Management request to cancel survey id: {} by user id: {}", id, userDetails.getId());
        SurveyDetailResponse response = surveyManagementService.cancel(id, request, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Hủy lịch khảo sát thành công", response));
    }

    @PatchMapping("/surveys/{id}/fail")
    @Operation(
            summary = "Báo khảo sát thất bại",
            description = "Khách vắng, không liên lạc được, không vào được nhà... Lần khảo sát ASSIGNED → CANCELLED, tự tạo lần "
                    + "mới PENDING cùng hình thức (chưa có lịch, người; chép danh sách đồ). Trả chi tiết lần MỚI."
    )
    public ResponseEntity<ApiResponse<SurveyDetailResponse>> failSurvey(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Valid @RequestBody FailSurveyRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Management request to mark survey id: {} as failed by user id: {}", id, userDetails.getId());
        SurveyDetailResponse response = surveyManagementService.fail(id, request, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã ghi nhận khảo sát thất bại", response));
    }

    @PostMapping("/surveys/{id}/resurvey")
    @Operation(
            summary = "Khảo sát lại (sau khi đã nộp)",
            description = "Lần SUBMITTED mới nhất; đơn NEW_PENDING_SURVEY / SURVEYED_PENDING_CONFIRM (chưa cọc) và khách chưa chấp "
                    + "nhận báo giá (6xxx). Lần cũ giữ SUBMITTED, báo giá đang mở hết hiệu lực, đơn về NEW_PENDING_SURVEY, tạo lần mới "
                    + "(có thể truyền luôn ngày / khung giờ / người), chép danh sách đồ, không chép ảnh. Trả lần MỚI."
    )
    public ResponseEntity<ApiResponse<SurveyDetailResponse>> resurvey(
            @Parameter(description = "ID lần khảo sát đã nộp", required = true) @PathVariable Integer id,
            @Valid @RequestBody ResurveyRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Management request to resurvey from survey id: {} by user id: {}", id, userDetails.getId());
        SurveyDetailResponse response = surveyManagementService.resurvey(id, request, userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tạo lịch khảo sát lại thành công", response));
    }

    @PostMapping(value = "/surveys/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Tải lên tệp đính kèm cho lịch khảo sát",
            description = "Lịch chưa bị hủy (kể cả đã nộp, để lưu giúp ảnh khách gửi qua Zalo...). Ảnh ≤ 10MB, video ≤ 50MB; "
                    + "tối đa 50 tệp mỗi lịch, trong đó tối đa 5 video. Field multipart: file (bắt buộc), "
                    + "category, subject, surveyItemId (tùy chọn)."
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
        log.info("Management request to upload attachment to survey id: {} by user id: {}", id, userDetails.getId());
        SurveyAttachmentResponse response = surveyAttachmentService.upload(id, file, new AttachmentUploadInfo(category, subject, surveyItemId),
                userDetails.getId(), true);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã tải lên tệp đính kèm", response));
    }

    @GetMapping("/surveys/{id}/attachments")
    @Operation(summary = "Danh sách tệp đính kèm của lịch khảo sát", description = "accessUrl có hạn 15 phút, gọi lại để lấy URL mới.")
    public ResponseEntity<ApiResponse<List<SurveyAttachmentResponse>>> listAttachments(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(surveyAttachmentService.list(id, userDetails.getId(), true)));
    }

    @DeleteMapping("/surveys/{id}/attachments/{attachmentId}")
    @Operation(summary = "Xóa tệp đính kèm", description = "Mọi tệp của lịch, khi lịch chưa nộp (SUBMITTED).")
    public ResponseEntity<ApiResponse<Void>> deleteAttachment(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id,
            @Parameter(description = "ID tệp đính kèm", required = true) @PathVariable Integer attachmentId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("Management request to delete attachment id: {} of survey id: {} by user id: {}", attachmentId, id, userDetails.getId());
        surveyAttachmentService.delete(id, attachmentId, userDetails.getId(), true);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa tệp đính kèm"));
    }

    @GetMapping("/surveys/movers")
    @Operation(summary = "Danh sách người để chọn đi khảo sát",
            description = "Nhân viên đang làm, tài khoản hoạt động, vai trò STAFF (tạm nhận MOVER), sắp theo họ tên; "
                    + "kèm photoSurveysHeld: số khảo sát qua ảnh đang được phân mà chưa nộp. userId dùng làm staffId khi phân người.")
    public ResponseEntity<ApiResponse<List<SurveyorOptionResponse>>> listMovers() {
        return ResponseEntity.ok(ApiResponse.ok(surveyQueryService.listSurveyors()));
    }

    @GetMapping("/surveys/movers/{staffId}/availability")
    @Operation(
            summary = "Lịch rảnh / bận của một người khảo sát trong ngày",
            description = "Mỗi khung giờ đang bật một phần tử: available = false kèm lý do SURVEY (đã có lịch khảo sát) "
                    + "hoặc OTHER_SCHEDULE (bận việc khác). Không truyền date thì lấy hôm nay. Chỉ để hiển thị, "
                    + "chặn trùng thật sự vẫn kiểm tra lúc lưu."
    )
    public ResponseEntity<ApiResponse<StaffAvailabilityResponse>> getStaffAvailability(
            @Parameter(description = "ID nhân viên (user id)", required = true) @PathVariable Long staffId,
            @Parameter(description = "Ngày cần xem (yyyy-MM-dd), mặc định hôm nay")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.ok(surveyQueryService.getStaffAvailability(staffId, date)));
    }

    @GetMapping("/surveys")
    @Operation(
            summary = "Tìm kiếm danh sách lịch khảo sát",
            description = "Lọc theo khoảng ngày, nhân viên, trạng thái, phương thức, mã đơn, số điện thoại liên hệ. "
                    + "Bộ lọc nhanh queue: PHOTO_READY (qua ảnh, chưa phân người, đã có ảnh; cũ nhất trước), "
                    + "ASSIGNED_NOT_SUBMITTED (đã phân, chưa nộp; phân lâu nhất trước), WAITING_PHOTOS (qua ảnh chưa nộp; "
                    + "chờ lâu nhất tính từ lúc đặt đơn trước). Không truyền sort và queue thì sắp theo ngày khảo sát rồi giờ bắt "
                    + "đầu, lịch chưa có ngày xếp cuối. Mỗi dòng có số ảnh, lúc phân, giờ đi, lúc đặt đơn, cờ departureSoon."
    )
    public ResponseEntity<ApiResponse<PageResponse<SurveySummaryResponse>>> searchSurveys(
            SurveyFilterRequest filter,
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.ok(surveyQueryService.search(filter, pageable)));
    }

    @GetMapping("/surveys/{id}")
    @Operation(
            summary = "Xem chi tiết một lịch khảo sát",
            description = "Kèm lộ trình, danh sách đồ của lần này, người phân / giờ phân / ghi chú phân công và các lần khảo sát "
                    + "khác của cùng đơn (mỗi lần có người khảo sát: gợi ý khi phân lại)."
    )
    public ResponseEntity<ApiResponse<SurveyDetailResponse>> getSurveyDetail(
            @Parameter(description = "ID lịch khảo sát", required = true) @PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.ok(surveyQueryService.getDetail(id)));
    }

    @GetMapping("/bookings/{bookingId}/surveys")
    @Operation(summary = "Mọi lần khảo sát của một đơn hàng", description = "Sắp mới nhất trước.")
    public ResponseEntity<ApiResponse<List<SurveySummaryResponse>>> getSurveysByBooking(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId) {
        return ResponseEntity.ok(ApiResponse.ok(surveyQueryService.getByBooking(bookingId)));
    }
}
