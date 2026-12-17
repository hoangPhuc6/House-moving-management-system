package com.example.house_moving_service.modules.inventory.service;

import java.util.Optional;

/**
 * Điểm mở rộng để inventory hỏi về chuyến vận chuyển mà không phụ thuộc module scheduling (giống
 * survey.StaffExternalScheduleChecker): module scheduling cài đặt (T-02, T-03). Inventory inject không bắt buộc:
 * chưa có bean cài đặt thì mọi thao tác của Leader bị từ chối (ERR_SLIP_NOT_LEADER), không đoán quyền.
 * Bean cài đặt không được phụ thuộc ngược các service phiếu vật tư để tránh vòng bean.
 */
public interface MovingTripAccess {

    /** Đơn của chuyến; chuyến không tồn tại thì empty. */
    Optional<Integer> findBookingIdOfSchedule(Integer scheduleId);

    /** userId (users.id) có phải Leader (schedule_staff_assignments.is_leader, chưa hủy) của chuyến thuộc đơn không. */
    boolean isLeader(Integer bookingId, Long userId);

    /** Chuyển field_stage của chuyến thuộc đơn sang MATERIALS_PICKED, trong transaction của người gọi. */
    void markMaterialsPicked(Integer bookingId, Long actorUserId);
}
