package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.dto.response.ResourceAvailabilityResponse;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Người khảo sát xem ngày nào còn xe và người. Số liệu lấy từ phần xếp lịch (xe rảnh, nhân viên rảnh theo khung giờ);
 * phần khảo sát chỉ gom theo ngày.
 */
public interface SurveyResourceAvailabilityService {

    /** Số ngày tối đa một lần xem. */
    int MAX_DAYS = 14;

    /**
     * Mỗi ngày trong [from, to] xét khung [startTime, endTime) của ngày đó; không truyền giờ thì xét cả ngày.
     *
     * @param from      để trống = hôm nay; không được trước hôm nay
     * @param to        để trống = from + 6 ngày; tối đa {@link #MAX_DAYS} ngày tính cả from
     * @param startTime truyền cùng endTime, endTime phải sau startTime
     * @throws com.example.house_moving_service.common.exception.AppException
     *         ERR_SURVEY_NOT_FOUND, ERR_SURVEY_FORBIDDEN (không phải người khảo sát của lịch),
     *         ERR_SURVEY_INVALID_DATE (khoảng ngày / giờ sai)
     */
    ResourceAvailabilityResponse getAvailability(Integer surveyId, Long userId, LocalDate from, LocalDate to,
                                                 LocalTime startTime, LocalTime endTime);
}
