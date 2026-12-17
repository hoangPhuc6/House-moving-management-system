package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.response.FieldMovingScheduleResponse;

import java.util.List;

/**
 * Nhân viên hiện trường xem chuyến của mình. Chuyển bước hiện trường (field_stage), chờ khách, quyết toán nằm ở
 * FieldStageService / FieldWaitService / FieldSettlementService.
 */
public interface FieldMovingScheduleService {

    /** Chi tiết chuyến; người gọi phải có phân công ASSIGNED trên chuyến (không có → ERR_MOVING_FORBIDDEN). */
    FieldMovingScheduleResponse getDetail(Integer id, Long userId);

    /** Các chuyến người gọi đang được phân công (ASSIGNED), mới nhất trước; mỗi dòng chỉ có thông tin tóm tắt. */
    List<FieldMovingScheduleResponse> getMySchedules(Long userId);
}
