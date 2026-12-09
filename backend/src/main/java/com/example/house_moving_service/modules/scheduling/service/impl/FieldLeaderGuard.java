package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra dùng chung cho thao tác của Leader ở hiện trường (bản phát sinh, đồng hồ chờ): chuyến tồn tại, người gọi là
 * Leader, khóa dòng chuyến rồi đọc field_stage. Không tự mở transaction: người gọi phải đang trong transaction để khóa
 * giữ tới khi ghi xong.
 */
@Component
@RequiredArgsConstructor
public class FieldLeaderGuard {

    private final MovingScheduleRepository movingScheduleRepository;

    /**
     * Chuyến tồn tại và người gọi là Leader của chuyến; trả đơn của chuyến.
     * Chuyến không có → ERR_MOVING_SCHEDULE_NOT_FOUND; không phải Leader → ERR_MOVING_NOT_SUPERVISOR.
     */
    public Integer requireLeaderBooking(Integer scheduleId, Long userId) {
        Integer bookingId = movingScheduleRepository.findBookingIdById(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        if (userId == null || !movingScheduleRepository.isLeaderOfBooking(bookingId, userId)) {
            throw new AppException(ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        }
        return bookingId;
    }

    /**
     * Khóa dòng chuyến (FOR UPDATE) tới hết transaction của người gọi rồi trả field_stage. Thứ tự khóa chuyến → đơn,
     * giống bắt đầu chuyến. Chuyến không có → ERR_MOVING_SCHEDULE_NOT_FOUND.
     */
    public FieldStage lockFieldStage(Integer scheduleId) {
        return movingScheduleRepository.lockFieldStageById(scheduleId)
                .map(FieldStage::valueOf)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
    }
}
