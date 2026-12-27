package com.example.house_moving_service.modules.scheduling.controller.management;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.scheduling.dto.request.AssignStaffRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.AssignVehiclesRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.AvailabilityQuery;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateMovingScheduleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.MovingScheduleFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.ManagementMovingScheduleResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingScheduleSummaryResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingStaffAvailabilityResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.TripCapacity;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;
import com.example.house_moving_service.modules.scheduling.service.CustomerRescheduleService;
import com.example.house_moving_service.modules.scheduling.service.ManagementMovingScheduleService;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleQueryService;
import com.example.house_moving_service.modules.scheduling.service.TripCapacityService;
import com.example.house_moving_service.security.access.StaffOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/management")
@StaffOnly
@RequiredArgsConstructor
@Tag(name = "Management - Moving schedules", description = "Điều phối lập lịch vận chuyển, phân công xe và nhân viên, đổi lịch")
@SecurityRequirement(name = "bearerAuth")
public class ManagementMovingScheduleController {

    private final ManagementMovingScheduleService movingScheduleService;
    private final MovingScheduleQueryService movingScheduleQueryService;
    private final CustomerRescheduleService customerRescheduleService;
    private final TripCapacityService tripCapacityService;

    @GetMapping("/moving-schedules")
    @Operation(
            summary = "Danh sách chuyến (phân trang)",
            description = "Lọc theo from / to (yyyy-MM-dd, chuyến giao với khoảng ngày), bookingStatus, fieldStage, bookingId, "
                    + "vehicleId, staffUserId (users.id, phân công còn hiệu lực). Mặc định sắp theo giờ bắt đầu tăng dần; page từ 0."
    )
    public ResponseEntity<ApiResponse<PageResponse<MovingScheduleSummaryResponse>>> search(
            @ParameterObject MovingScheduleFilterRequest filter,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(movingScheduleQueryService.search(filter, pageable)));
    }

    @GetMapping("/moving-schedules/available-vehicles")
    @Operation(
            summary = "Xe rảnh trong khung giờ",
            description = "Bắt buộc start, end (ISO, vd 2026-11-20T08:00:00). Xe ACTIVE không ở chuyến nào khác còn giữ xe trùng giờ "
                    + "và không có lịch nghỉ (bảo dưỡng / sửa / đăng kiểm) trùng ngày. excludeScheduleId: bỏ qua chuyến đang sửa; "
                    + "vehicleTypeId: lọc theo loại xe."
    )
    public ResponseEntity<ApiResponse<List<VehicleResponse>>> availableVehicles(@ParameterObject AvailabilityQuery query) {
        return ResponseEntity.ok(ApiResponse.success(movingScheduleQueryService.findAvailableVehicles(query)));
    }

    @GetMapping("/moving-schedules/available-staff")
    @Operation(
            summary = "Nhân viên hiện trường và tình trạng rảnh trong khung giờ",
            description = "Bắt buộc start, end. Trả mọi nhân viên role STAFF đang làm việc, kèm hạng bằng lái, kỹ năng, available và busyReason "
                    + "(MOVING = trùng chuyến khác, LEAVE = lịch nghỉ, SURVEY = trùng lịch khảo sát). excludeScheduleId: bỏ qua chuyến đang sửa."
    )
    public ResponseEntity<ApiResponse<List<MovingStaffAvailabilityResponse>>> availableStaff(@ParameterObject AvailabilityQuery query) {
        return ResponseEntity.ok(ApiResponse.success(movingScheduleQueryService.findStaffAvailability(query)));
    }

    @PostMapping("/bookings/{bookingId}/moving-schedules")
    @Operation(
            summary = "Tạo chuyến vận chuyển cho đơn",
            description = "Đơn phải QUOTED_PENDING_SCHEDULE (đã đặt cọc), có báo giá đã chấp nhận và chưa có chuyến (mỗi đơn 1 chuyến; "
                    + "trùng → 409). Giờ bắt đầu ở tương lai, kết thúc sau bắt đầu, tối đa app.moving.max-schedule-hours (mặc định 24h). "
                    + "Đơn chỉ sang ASSIGNED khi đã xếp đủ xe và người. Giờ dạng ISO, vd 2026-11-20T08:00:00."
    )
    public ResponseEntity<ApiResponse<ManagementMovingScheduleResponse>> create(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Valid @RequestBody CreateMovingScheduleRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        ManagementMovingScheduleResponse response = movingScheduleService.create(bookingId, request, userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Tạo lịch vận chuyển thành công", response));
    }

    @PatchMapping("/bookings/{bookingId}/reschedule")
    @Operation(
            summary = "Điều phối đổi giờ đi của đơn",
            description = "Từ lúc đặt tới trước khi đội bắt đầu, kể cả đơn chưa có chuyến hoặc đã qua giờ đi. Bắt buộc ghi lý do. "
                    + "Giờ mới ở tương lai, sau ngày khảo sát đang hẹn (8007). Đã có chuyến thì chuyến dời theo, giữ thời lượng; "
                    + "đội đã xếp bận ở giờ mới thì teamReleased = true và đơn chờ xếp lại."
    )
    public ResponseEntity<ApiResponse<CustomerRescheduleMovingResponse>> rescheduleBooking(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Valid @RequestBody ManagementRescheduleBookingRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã đổi giờ đi",
                customerRescheduleService.rescheduleByManagement(bookingId, request, userDetails.getId())));
    }

    @GetMapping("/bookings/{bookingId}/shortages")
    @Operation(
            summary = "Xem trước giờ mới có đủ xe và người không",
            description = "Xe và người còn thiếu nếu đơn đi lúc startAt, theo báo giá đã chấp nhận; rỗng = đủ. Tính cả các đơn đã "
                    + "cọc chưa xếp đội. Đơn chưa có báo giá được chấp nhận → rỗng."
    )
    public ResponseEntity<ApiResponse<List<String>>> findShortages(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt) {
        return ResponseEntity.ok(ApiResponse.ok(customerRescheduleService.findShortagesAt(bookingId, startAt)));
    }

    @GetMapping("/moving-schedules/capacity")
    @Operation(
            summary = "Xe và người còn nhận thêm được trong khung giờ",
            description = "Khác available-vehicles / available-staff: đơn đã cọc chưa xếp đội cũng tính là đang giữ xe và người. "
                    + "Dùng khi duyệt đơn thuê xe."
    )
    public ResponseEntity<ApiResponse<TripCapacity>> getCapacity(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,
            @RequestParam(required = false) Integer excludeBookingId) {
        if (!end.isAfter(start)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "end phải sau start");
        }
        return ResponseEntity.ok(ApiResponse.ok(tripCapacityService.capacityOf(
                List.of(new TripCapacityService.Window(start, end)), excludeBookingId).getFirst()));
    }

    @GetMapping("/bookings/{bookingId}/moving-schedule")
    @Operation(summary = "Chuyến của đơn", description = "Giống chi tiết chuyến; đơn chưa có chuyến → 200, không có data.")
    public ResponseEntity<ApiResponse<ManagementMovingScheduleResponse>> getByBooking(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId) {
        return ResponseEntity.ok(ApiResponse.success(movingScheduleService.getByBooking(bookingId)));
    }

    @GetMapping("/moving-schedules/{id}")
    @Operation(summary = "Chi tiết chuyến", description = "Kèm mọi phân công xe / nhân viên (cả dòng đã hủy), nhật ký và "
            + "team: so đội với báo giá (số người, số xe từng loại, tài xế, Leader) và danh sách còn thiếu.")
    public ResponseEntity<ApiResponse<ManagementMovingScheduleResponse>> getDetail(
            @Parameter(description = "ID chuyến", required = true) @PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(movingScheduleService.getDetail(id)));
    }

    @PutMapping("/moving-schedules/{id}/vehicles")
    @Operation(
            summary = "Phân công xe (ghi đè danh sách)",
            description = "Đơn QUOTED_PENDING_SCHEDULE / ASSIGNED và đội chưa bắt đầu (NOT_STARTED). Xe ACTIVE, không ở chuyến khác "
                    + "trùng giờ (chạm biên không tính), không có lịch nghỉ trùng ngày. Xe bị bỏ thì tài xế của xe đó cũng bị gỡ. "
                    + "Đủ đội theo báo giá → đơn ASSIGNED; thiếu lại → QUOTED_PENDING_SCHEDULE."
    )
    public ResponseEntity<ApiResponse<ManagementMovingScheduleResponse>> assignVehicles(
            @Parameter(description = "ID chuyến", required = true) @PathVariable Integer id,
            @Valid @RequestBody AssignVehiclesRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Phân công xe thành công",
                movingScheduleService.assignVehicles(id, request, userDetails.getId())));
    }

    @PutMapping("/moving-schedules/{id}/staff")
    @Operation(
            summary = "Phân công nhân viên (ghi đè danh sách)",
            description = "Mỗi người: userId (users.id, role STAFF), role DRIVER (kèm vehicleId của chuyến, mỗi xe 1 tài xế, phải có "
                    + "bằng còn hạn) hoặc LOADER (không có xe), leader (tối đa 1; không chọn thì lấy tài xế xe lớn nhất). Tổng người "
                    + "không vượt số chỗ của các xe. Không trùng chuyến khác, lịch nghỉ, lịch khảo sát. Đủ đội → đơn ASSIGNED."
    )
    public ResponseEntity<ApiResponse<ManagementMovingScheduleResponse>> assignStaff(
            @Parameter(description = "ID chuyến", required = true) @PathVariable Integer id,
            @Valid @RequestBody AssignStaffRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Phân công nhân viên thành công",
                movingScheduleService.assignStaff(id, request, userDetails.getId())));
    }

    @PatchMapping("/moving-schedules/{id}/reschedule")
    @Operation(
            summary = "Đổi lịch chuyến",
            description = "Đơn QUOTED_PENDING_SCHEDULE / ASSIGNED và đội chưa bắt đầu. Giờ mới theo cùng quy tắc như khi tạo; xe và "
                    + "nhân viên đang phân công phải còn rảnh ở giờ mới. Ghi nhật ký RESCHEDULE kèm lý do."
    )
    public ResponseEntity<ApiResponse<ManagementMovingScheduleResponse>> reschedule(
            @Parameter(description = "ID chuyến", required = true) @PathVariable Integer id,
            @Valid @RequestBody RescheduleMovingRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đổi lịch chuyến thành công",
                movingScheduleService.reschedule(id, request, userDetails.getId())));
    }
}
