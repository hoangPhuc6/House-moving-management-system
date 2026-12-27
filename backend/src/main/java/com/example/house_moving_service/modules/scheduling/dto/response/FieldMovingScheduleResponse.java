package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.quotation.dto.response.RevisionSummary;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;

/** Chuyến cho nhân viên được phân công. Danh sách "chuyến của tôi" không kèm route / staff / vehicles / logs. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FieldMovingScheduleResponse(
        Integer id,
        Integer bookingId,
        String bookingCode,
        BookingStatus bookingStatus,
        // Gói thuê xe không có danh sách đồ khảo sát và phiếu vật tư
        ServiceMode serviceMode,
        FieldStage fieldStage,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        LocalDateTime actualStartAt,
        LocalDateTime actualEndAt,
        Long delayMinutes,
        StaffAssignmentRole myRole,
        boolean iAmLeader,
        // Xe tôi lái (chỉ DRIVER)
        String myLicensePlate,
        String contactName,
        String contactPhone,
        BookingRouteResponse route,
        List<MovingStaffResponse> staff,
        List<MovingVehicleResponse> vehicles,
        List<MovingLogEntry> logs,
        // Bản phát sinh đội đã báo tại điểm đi và phản hồi của khách, mới nhất trước (chỉ Leader)
        List<RevisionSummary> revisions,
        // false: đơn không lấy gì ở kho, bỏ bước nhận vật tư
        Boolean materialsRequired
) {
}
