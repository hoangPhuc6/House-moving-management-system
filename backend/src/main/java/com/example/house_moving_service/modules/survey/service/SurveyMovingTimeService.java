package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySlotCheckResponse;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Người khảo sát xử lý trùng lịch ngay tại nhà khách: xem giờ khách chọn còn xe không, giờ nào còn, rồi đổi giờ đi trước
 * khi gửi báo giá. Chỉ lịch khảo sát của mình (5011) và đang làm (ASSIGNED).
 */
public interface SurveyMovingTimeService {

    /** Giờ hoạt động: xe bắt đầu đi trong [OPEN_TIME, LAST_START_TIME], cùng số với giao diện đặt đơn. */
    LocalTime OPEN_TIME = LocalTime.of(6, 0);
    LocalTime LAST_START_TIME = LocalTime.of(20, 0);

    /**
     * @param needs xe, người và số giờ đang đề xuất
     * @param date  ngày cần tìm giờ trống; null = ngày khách chọn
     */
    SurveySlotCheckResponse check(Integer surveyId, Long userId, TripNeeds needs, LocalDate date);

    CustomerRescheduleMovingResponse changeMovingTime(Integer surveyId, Long userId, ManagementRescheduleBookingRequest request);
}
