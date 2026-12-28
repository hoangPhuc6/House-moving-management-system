package com.example.house_moving_service.modules.scheduling.service;

import java.time.LocalDateTime;
import java.util.List;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;

/** Dời giờ xe đi của đơn: khách tự dời, hoặc Điều phối / người khảo sát dời giúp. */
public interface CustomerRescheduleService {

    /**
     * Điều phối dời giờ xe đi, tự đổi hoặc khi duyệt yêu cầu của khách, bắt buộc ghi lý do. Từ lúc đặt tới trước khi xe
     * chạy, kể cả đơn đã qua giờ đi. Giờ mới phải ở tương lai và sau ngày khảo sát đang hẹn (8007). Đã có chuyến thì
     * chuyến dời theo, giữ nguyên thời lượng. Xe hoặc người đã xếp bận ở giờ mới thì trả đội, đơn về
     * QUOTED_PENDING_SCHEDULE để xếp lại.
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
