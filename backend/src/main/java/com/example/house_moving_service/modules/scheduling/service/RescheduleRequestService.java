package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.RescheduleRequestResponse;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;

import java.util.List;

/**
 * Khách xin đổi giờ chuyển nhà hoặc lịch khảo sát, Điều phối duyệt hoặc từ chối. Lịch chỉ đổi khi duyệt; trong lúc chờ,
 * lịch cũ, xe và người đã xếp giữ nguyên. Mỗi đơn chỉ một yêu cầu chờ cho từng loại lịch (8026).
 */
public interface RescheduleRequestService {

    /** Xin đổi giờ xe đi: từ lúc đặt tới trước khi xe chạy, giờ mới ở tương lai và khác giờ hiện tại. */
    RescheduleRequestResponse requestMoving(Integer bookingId, CustomerRescheduleMovingRequest request, Long customerUserId);

    /** Xin đổi lịch hoặc hình thức khảo sát: lần khảo sát chưa nộp kết quả, kể cả đã phân người. */
    RescheduleRequestResponse requestSurvey(Integer bookingId, Integer surveyId, CustomerRescheduleSurveyRequest request,
                                            Long customerUserId);

    /** Mọi yêu cầu của đơn, mới nhất trước. */
    List<RescheduleRequestResponse> getByBooking(Integer bookingId, Long customerUserId);

    /** Khách rút yêu cầu còn chờ. */
    RescheduleRequestResponse withdraw(Integer bookingId, Integer requestId, Long customerUserId);

    /** Yêu cầu đang chờ của mọi đơn, gửi trước xếp trước. */
    List<RescheduleRequestResponse> getPending();

    /**
     * Duyệt và đổi lịch luôn. Giờ đi mới thiếu xe hoặc người → 4010; đội đã xếp bận ở giờ mới thì trả đội, đơn về chờ
     * xếp lại. Lịch khảo sát mới mà người khảo sát bận → 5006 / 5018, chọn người khác bằng staffId.
     */
    RescheduleRequestResponse approve(Integer requestId, Long staffId, Long coordinatorUserId);

    /** Từ chối, giữ lịch cũ. */
    RescheduleRequestResponse reject(Integer requestId, String reason, Long coordinatorUserId);
}
