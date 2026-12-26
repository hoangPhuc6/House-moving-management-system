package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;

/** Dời giờ xe đi của đơn: khách tự dời, hoặc Điều phối dời giúp. */
public interface CustomerRescheduleService {

    /**
     * Dời giờ xe đi của đơn, miễn phí, từ lúc đặt tới trước khi xe chạy, khi còn ít nhất reschedule_lock_hours trước giờ
     * hiện tại (8025); giờ mới cũng phải cách bây giờ ít nhất chừng đó và sau ngày khảo sát đang hẹn (8007).
     * Đã có chuyến thì chuyến dời theo, giữ nguyên thời lượng. Xe hoặc người đã xếp bận ở giờ mới thì trả đội, đơn về
     * QUOTED_PENDING_SCHEDULE để Điều phối xếp lại.
     */
    CustomerRescheduleMovingResponse reschedule(Integer bookingId, CustomerRescheduleMovingRequest request, Long customerUserId);

    /**
     * Điều phối dời giúp, bắt buộc ghi lý do: cùng quy tắc với khách nhưng không vướng reschedule_lock_hours, dời được cả
     * đơn đã qua giờ đi. Giờ mới phải ở tương lai và sau ngày khảo sát đang hẹn (8007).
     */
    CustomerRescheduleMovingResponse rescheduleByManagement(Integer bookingId, ManagementRescheduleBookingRequest request,
                                                            Long staffUserId);
}
