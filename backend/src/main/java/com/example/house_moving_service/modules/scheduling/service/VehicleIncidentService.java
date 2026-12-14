package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.ReportVehicleIncidentRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ResolveVehicleIncidentRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.VehicleIncidentFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleIncidentResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Sự cố xe trong chuyến (bảng vehicle_incidents). Nhân viên trên chuyến báo; điều phối xử lý: thay xe, thay tài xế,
 * cho xe hỏng nghỉ sửa (resource_downtimes REPAIR). Mọi thao tác ghi đều ghi nhật ký chuyến và booking_audit_logs.
 */
public interface VehicleIncidentService {

    /**
     * Nhân viên có phân công ASSIGNED trên chuyến (không có → ERR_MOVING_FORBIDDEN) báo sự cố của một xe đang chạy
     * chuyến. Đơn phải ASSIGNED / IN_TRANSIT và đội chưa bàn giao (ERR_MOVING_INVALID_STATUS). Xe còn sự cố chưa xử lý
     * trên chuyến → ERR_INCIDENT_INVALID_STATUS.
     */
    VehicleIncidentResponse report(Integer scheduleId, ReportVehicleIncidentRequest request, Long userId);

    /** Sự cố của chuyến cho nhân viên được phân công, mới nhất trước. */
    List<VehicleIncidentResponse> getOfSchedule(Integer scheduleId, Long userId);

    PageResponse<VehicleIncidentResponse> search(VehicleIncidentFilterRequest filter, Pageable pageable);

    VehicleIncidentResponse getById(Integer id);

    /**
     * Xử lý sự cố REPORTED → RESOLVED (khác → ERR_INCIDENT_INVALID_STATUS). Thay xe / tài xế chỉ khi đơn còn
     * QUOTED_PENDING_SCHEDULE / ASSIGNED / IN_TRANSIT và đội chưa bàn giao; xe / người thay phải rảnh trong phần còn
     * lại của chuyến (trùng chuyến, lịch nghỉ, lịch khảo sát) và tài xế thay phải có bằng còn hạn.
     */
    VehicleIncidentResponse resolve(Integer id, ResolveVehicleIncidentRequest request, Long actorUserId);
}
