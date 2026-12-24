package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;

/** Khách tự dời lịch chuyển. */
public interface CustomerRescheduleService {

    /**
     * Dời giờ xe đi của đơn, miễn phí, từ lúc đặt tới trước khi xe chạy, khi còn ít nhất reschedule_lock_hours trước giờ
     * hiện tại (8025); giờ mới cũng phải cách bây giờ ít nhất chừng đó và sau ngày khảo sát đang hẹn (8007).
     * Đã có chuyến thì chuyến dời theo, giữ nguyên thời lượng. Xe hoặc người đã xếp bận ở giờ mới thì trả đội, đơn về
     * QUOTED_PENDING_SCHEDULE để Điều phối xếp lại.
     */
    CustomerRescheduleMovingResponse reschedule(Integer bookingId, CustomerRescheduleMovingRequest request, Long customerUserId);
}
