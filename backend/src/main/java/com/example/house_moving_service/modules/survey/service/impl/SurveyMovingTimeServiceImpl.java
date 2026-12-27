package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.config.PricingProperties;
import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;
import com.example.house_moving_service.modules.scheduling.service.CustomerRescheduleService;
import com.example.house_moving_service.modules.scheduling.service.TripCapacityService;
import com.example.house_moving_service.modules.survey.dto.response.SurveySlotCheckResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.SurveyMovingTimeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SurveyMovingTimeServiceImpl implements SurveyMovingTimeService {

    private final BookingSurveyRepository bookingSurveyRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final TripCapacityService tripCapacityService;
    private final CustomerRescheduleService customerRescheduleService;
    private final PricingProperties pricingProperties;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public SurveySlotCheckResponse check(Integer surveyId, Long userId, TripNeeds needs, LocalDate date) {
        if (needs.hours() == null || needs.hours().signum() <= 0) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "số giờ phải lớn hơn 0");
        }
        BookingSurvey survey = findMine(surveyId, userId);
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(survey.getBooking().getId());
        LocalDateTime desired = booking.desiredStartAt();
        LocalDate day = date != null ? date : desired.toLocalDate();

        // Giờ hiện tại đứng đầu, sau đó là các giờ chẵn chọn được: hỏi một lần cho cả danh sách
        List<LocalDateTime> starts = new ArrayList<>(List.of(desired));
        starts.addAll(selectableStarts(survey, day));
        List<List<String>> shortages = tripCapacityService.findShortages(starts, needs, booking.id());
        List<LocalTime> free = new ArrayList<>();
        for (int i = 1; i < starts.size(); i++) {
            if (shortages.get(i).isEmpty()) {
                free.add(starts.get(i).toLocalTime());
            }
        }
        return new SurveySlotCheckResponse(booking.id(), desired, shortages.getFirst(), day, free);
    }

    /** Chỉ những giờ đổi sang được thật: sau ngày khảo sát đang hẹn và còn đủ thời gian để khách cọc. */
    private List<LocalDateTime> selectableStarts(BookingSurvey survey, LocalDate day) {
        if (survey.getSurveyDate() != null && !survey.getSurveyDate().isBefore(day)) {
            return List.of();
        }
        LocalDateTime earliest = LocalDateTime.now(clock).plusHours(pricingProperties.getMinLeadHours());
        List<LocalDateTime> starts = new ArrayList<>();
        for (int hour = OPEN_TIME.getHour(); hour <= LAST_START_TIME.getHour(); hour++) {
            LocalDateTime start = day.atTime(hour, 0);
            if (start.isAfter(earliest)) {
                starts.add(start);
            }
        }
        return starts;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerRescheduleMovingResponse changeMovingTime(Integer surveyId, Long userId,
                                                             ManagementRescheduleBookingRequest request) {
        BookingSurvey survey = findMine(surveyId, userId);
        LocalTime time = request.getStartAt().toLocalTime();
        if (time.isBefore(OPEN_TIME) || time.isAfter(LAST_START_TIME)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME,
                    "xe chỉ bắt đầu đi từ " + OPEN_TIME + " đến " + LAST_START_TIME);
        }
        return customerRescheduleService.rescheduleBySurveyor(survey.getBooking().getId(), request, userId);
    }

    private BookingSurvey findMine(Integer surveyId, Long userId) {
        BookingSurvey survey = bookingSurveyRepository.findById(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
        if (survey.getSurveyorUserId() == null || !survey.getSurveyorUserId().equals(userId)) {
            throw new AppException(ErrorCode.ERR_SURVEY_FORBIDDEN);
        }
        // Đã gửi báo giá hoặc lịch đã hủy: từ đây Điều phối đổi giờ
        if (survey.getStatus() != SurveyStatus.ASSIGNED) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        return survey;
    }
}
