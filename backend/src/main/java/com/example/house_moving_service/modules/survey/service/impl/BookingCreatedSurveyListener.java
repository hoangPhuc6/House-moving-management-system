package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.event.BookingCreatedEvent;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Khách đặt đơn trọn gói → tạo lần khảo sát đầu tiên (PENDING) với hình thức, ngày, khung giờ khách chọn.
 * Chạy chung transaction đặt đơn: lịch không hợp lệ thì ném lỗi và đơn không được lưu.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class BookingCreatedSurveyListener {

    private final BookingSurveyRepository bookingSurveyRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final SurveyScheduleValidator surveyScheduleValidator;

    @EventListener
    @Transactional(rollbackFor = Exception.class)
    public void onBookingCreated(BookingCreatedEvent event) {
        SurveyMethod method = event.surveyMethod();
        // Gói không khảo sát (chỉ thuê xe)
        if (method == null) {
            return;
        }

        LocalDate date = null;
        SurveyTimeSlot slot = null;
        // Khảo sát qua ảnh không có lịch hẹn: bỏ qua ngày / khung giờ nếu có gửi kèm
        if (method.hasAppointment()) {
            if (event.surveyDate() == null || event.surveyTimeSlotId() == null) {
                throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE,
                        "khảo sát qua video hoặc tận nơi cần chọn ngày và khung giờ");
            }
            date = event.surveyDate();
            // Khung giờ phải đang dùng; ngày chưa qua và trước ngày chuyển nhà
            slot = surveyScheduleValidator.validate(new ScheduleCheck(date, event.surveyTimeSlotId(), null,
                    event.desiredStartAt(), null));
        }

        BookingSurvey saved = bookingSurveyRepository.save(BookingSurvey.builder()
                .booking(bookingWorkflowService.getReference(event.bookingId()))
                .surveyMethod(method)
                .status(SurveyStatus.PENDING)
                .surveyDate(date)
                .timeSlot(slot)
                .build());

        log.info("Created survey id: {} ({}) for new booking id: {}", saved.getId(), method, event.bookingId());
    }
}
