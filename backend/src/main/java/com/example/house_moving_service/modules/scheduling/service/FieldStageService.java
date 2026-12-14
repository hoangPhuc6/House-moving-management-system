package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.response.FieldStageResponse;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;

/**
 * Leader chuyển bước hiện trường của chuyến (field_stage): MATERIALS_PICKED (hoặc NOT_STARTED nếu đơn không có phiếu
 * vật tư) → WORKING → MOVING → ARRIVED. Sang WORKING thì đơn ASSIGNED → IN_TRANSIT và ghi actual_start_at.
 * HANDED_OVER không do Leader bấm mà do khách xác nhận quyết toán.
 */
public interface FieldStageService {

    /**
     * Chuyến không tồn tại → ERR_MOVING_SCHEDULE_NOT_FOUND; không phải Leader → ERR_MOVING_NOT_SUPERVISOR; bước không
     * hợp lệ (hoặc NOT_STARTED → WORKING khi đơn có phiếu vật tư) → ERR_MOVING_INVALID_STATUS; đơn không ở trạng thái
     * vận chuyển → ERR_MOVING_BOOKING_INVALID_STATUS; đồng hồ chờ đang chạy → ERR_MOVING_WAIT_RUNNING; sang WORKING
     * khi còn bản phát sinh chờ khách → ERR_MOVING_PENDING_ADJUSTMENT.
     */
    FieldStageResponse advance(Integer scheduleId, FieldStage to, Long userId);
}
