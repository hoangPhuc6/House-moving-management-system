package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.response.WaitStatusResponse;

/**
 * Đồng hồ chờ khách của chuyến, do Leader bấm. Cộng dồn nhiều lần chờ; phần miễn phí (wait_free_minutes) tính trên
 * tổng; mỗi lần dừng làm tròn xuống theo phút. Phí chờ ghi vào moving_schedules.wait_fee, thanh toán cuối cộng thêm.
 * Mọi hàm: chuyến không tồn tại → ERR_MOVING_SCHEDULE_NOT_FOUND; không phải Leader → ERR_MOVING_NOT_SUPERVISOR.
 */
public interface FieldWaitService {

    /** Đồng hồ chờ và phí hiện tại. */
    WaitStatusResponse get(Integer scheduleId, Long userId);

    /**
     * Bắt đầu chờ. Đơn phải ASSIGNED / IN_TRANSIT (sai → ERR_MOVING_BOOKING_INVALID_STATUS); field_stage phải là
     * NOT_STARTED / MATERIALS_PICKED (chờ ở điểm đi) hoặc ARRIVED (chờ ở điểm đến), sai → ERR_MOVING_INVALID_STATUS.
     * Đồng hồ đang chạy → ERR_MOVING_WAIT_RUNNING.
     */
    WaitStatusResponse start(Integer scheduleId, Long userId);

    /**
     * Dừng chờ ở bước nào cũng được, cộng số phút vào tổng rồi tính lại phí chờ. Đơn phải ASSIGNED / IN_TRANSIT /
     * PENDING_PAYMENT_OR_CLAIM (đã bàn giao mà quên dừng vẫn dừng được); đồng hồ không chạy →
     * ERR_MOVING_WAIT_NOT_RUNNING. WAIT_FEE đang tắt thì vẫn dừng, phí chờ 0.
     */
    WaitStatusResponse stop(Integer scheduleId, Long userId);
}
