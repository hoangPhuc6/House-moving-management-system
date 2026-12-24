package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;

import java.util.List;

/** Khách hàng xem lịch khảo sát của đơn mình và tự đổi lịch khi chưa phân người khảo sát. */
public interface CustomerSurveyService {

    /** Mọi lần khảo sát của đơn, mới nhất trước. Đơn không phải của người gọi → ERR_BOOKING_FORBIDDEN. */
    List<CustomerSurveyResponse> getByBooking(Integer bookingId, Long currentUserId);

    /**
     * Khách đổi hình thức, ngày + khung giờ hẹn: khảo sát phải còn PENDING (chưa phân người), đã phân người thì liên hệ
     * Điều phối. Đổi sang PHOTO thì bỏ lịch hẹn; sang ON_SITE phải trong bán kính khảo sát tận nơi
     * (ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED). Ảnh khách đã gửi vẫn giữ.
     * Đơn của người khác → ERR_BOOKING_FORBIDDEN; khảo sát không thuộc đơn → ERR_SURVEY_NOT_FOUND;
     * đã phân người / qua ảnh → ERR_SURVEY_INVALID_STATUS; đơn đã đóng → ERR_SURVEY_BOOKING_INVALID_STATUS;
     * ngày / khung giờ không hợp lệ → lỗi của phần kiểm lịch.
     */
    CustomerSurveyResponse reschedule(Integer bookingId, Integer surveyId, CustomerRescheduleSurveyRequest request,
                                      Long currentUserId);
}
