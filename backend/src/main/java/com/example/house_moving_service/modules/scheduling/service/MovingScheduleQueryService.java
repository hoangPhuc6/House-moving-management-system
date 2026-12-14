package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.AvailabilityQuery;
import com.example.house_moving_service.modules.scheduling.dto.request.MovingScheduleFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingScheduleSummaryResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingStaffAvailabilityResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

/** Tra cứu cho điều phối: danh sách chuyến, xe rảnh, nhân viên rảnh theo khung giờ. */
public interface MovingScheduleQueryService {

    PageResponse<MovingScheduleSummaryResponse> search(MovingScheduleFilterRequest filter, Pageable pageable);

    /** Xe ACTIVE không trùng chuyến còn giữ xe và không có lịch nghỉ trong [start, end); lọc thêm theo loại xe nếu truyền. */
    List<VehicleResponse> findAvailableVehicles(AvailabilityQuery query);

    /** Mọi nhân viên hiện trường (role STAFF) đang làm việc, kèm cờ rảnh và lý do bận (MOVING / LEAVE / SURVEY). */
    List<MovingStaffAvailabilityResponse> findStaffAvailability(AvailabilityQuery query);
}
