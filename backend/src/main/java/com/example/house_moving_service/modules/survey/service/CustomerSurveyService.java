package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;

import java.util.List;

/** Khách hàng xem lịch khảo sát của đơn mình và tự đổi lịch khi chưa phân người khảo sát. */
public interface CustomerSurveyService {

    /** Mọi lần khảo sát của đơn, mới nhất trước. Đơn không phải của người gọi → ERR_BOOKING_FORBIDDEN. */
    List<CustomerSurveyResponse> getByBooking(Integer bookingId, Long currentUserId);

    /**
     * Khách đổi ngày + khung giờ hẹn: khảo sát phải còn PENDING (chưa phân người) và hình thức có lịch hẹn
     * (VIDEO_CALL, ON_SITE); không đổi được hình thức. Đã phân người thì liên hệ Điều phối.
     * Đơn của người khác → ERR_BOOKING_FORBIDDEN; khảo sát không thuộc đơn → ERR_SURVEY_NOT_FOUND;
     * đã phân người / qua ảnh → ERR_SURVEY_INVALID_STATUS; đơn đã đóng → ERR_SURVEY_BOOKING_INVALID_STATUS;
     * ngày / khung giờ không hợp lệ → lỗi của phần kiểm lịch.
     */
    CustomerSurveyResponse reschedule(Integer bookingId, Integer surveyId, CustomerRescheduleSurveyRequest request,
                                      Long currentUserId);
}
