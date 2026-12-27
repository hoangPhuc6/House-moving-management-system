package com.example.house_moving_service.modules.scheduling.service;

import java.time.LocalDateTime;
import java.util.List;
import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;

/** Dời giờ xe đi của đơn: khách tự dời, hoặc Điều phối / người khảo sát dời giúp. */
public interface CustomerRescheduleService {

    /**
     * Dời giờ xe đi của đơn, miễn phí, từ lúc đặt tới trước khi xe chạy, khi còn ít nhất reschedule_lock_hours trước giờ
     * hiện tại (8025); giờ mới cũng phải cách bây giờ ít nhất chừng đó và sau ngày khảo sát đang hẹn (8007).
     * Đã có chuyến thì chuyến dời theo, giữ nguyên thời lượng. Xe hoặc người đã xếp bận ở giờ mới thì trả đội, đơn về
     * QUOTED_PENDING_SCHEDULE để Điều phối xếp lại. Đơn đã cọc mà giờ mới không còn đủ xe hoặc người → 4011.
     */
    CustomerRescheduleMovingResponse reschedule(Integer bookingId, CustomerRescheduleMovingRequest request, Long customerUserId);

    /**
     * Điều phối dời giúp, bắt buộc ghi lý do: cùng quy tắc với khách nhưng không vướng reschedule_lock_hours, dời được cả
     * đơn đã qua giờ đi. Giờ mới phải ở tương lai và sau ngày khảo sát đang hẹn (8007).
     */
    CustomerRescheduleMovingResponse rescheduleByManagement(Integer bookingId, ManagementRescheduleBookingRequest request,
                                                            Long staffUserId);

    /**
     * Người khảo sát dời giúp ngay lúc khảo sát, sau khi hỏi khách. Cùng quy tắc với Điều phối; người gọi đã kiểm đây là
     * lịch khảo sát của mình và đơn chưa gửi báo giá.
     */
    CustomerRescheduleMovingResponse rescheduleBySurveyor(Integer bookingId, ManagementRescheduleBookingRequest request,
                                                          Long surveyorUserId);

    /**
     * Xe và người còn thiếu nếu đơn đi lúc startAt, theo báo giá đã chấp nhận hoặc đang chờ khách; rỗng = đủ hoặc đơn
     * chưa có báo giá. Để Điều phối thấy trước khi đổi giờ, không chặn vì có khi phải dời lần lượt hai đơn cho nhau.
     */
    List<String> findShortagesAt(Integer bookingId, LocalDateTime startAt);
}
