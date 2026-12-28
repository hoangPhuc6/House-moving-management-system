package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;

import java.util.List;

/** Khách hàng xem lịch khảo sát của đơn mình và xin đổi lịch. */
public interface CustomerSurveyService {

    /** Mọi lần khảo sát của đơn, mới nhất trước. Đơn không phải của người gọi → ERR_BOOKING_FORBIDDEN. */
    List<CustomerSurveyResponse> getByBooking(Integer bookingId, Long currentUserId);

    /**
     * Kiểm khách có xin đổi hình thức, ngày và khung giờ hẹn như vậy được không, chưa đổi gì (Điều phối duyệt mới đổi).
     * Khảo sát phải còn PENDING / ASSIGNED. Đổi sang ON_SITE phải trong bán kính khảo sát tận nơi
     * (ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED). Đơn của người khác → ERR_BOOKING_FORBIDDEN; khảo sát không thuộc đơn →
     * ERR_SURVEY_NOT_FOUND; đã nộp, đã hủy, hoặc qua ảnh mà không đổi hình thức → ERR_SURVEY_INVALID_STATUS; đơn đã đóng →
     * ERR_SURVEY_BOOKING_INVALID_STATUS; ngày hoặc khung giờ không hợp lệ → lỗi của phần kiểm lịch.
     *
     * @return hình thức sau khi đổi
     */
    SurveyMethod checkReschedule(Integer bookingId, Integer surveyId, CustomerRescheduleSurveyRequest request, Long currentUserId);
}
