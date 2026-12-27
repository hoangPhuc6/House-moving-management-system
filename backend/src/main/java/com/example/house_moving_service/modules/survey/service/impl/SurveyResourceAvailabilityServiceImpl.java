package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.scheduling.dto.response.TripCapacity;
import com.example.house_moving_service.modules.scheduling.service.TripCapacityService.Window;
import com.example.house_moving_service.modules.scheduling.service.TripCapacityService;
import com.example.house_moving_service.modules.survey.dto.response.ResourceAvailabilityResponse;
import com.example.house_moving_service.modules.survey.dto.response.ResourceAvailabilityResponse.Day;
import com.example.house_moving_service.modules.survey.dto.response.ResourceAvailabilityResponse.VehicleTypeCount;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.SurveyResourceAvailabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SurveyResourceAvailabilityServiceImpl implements SurveyResourceAvailabilityService {

    private static final int DEFAULT_DAYS = 7;

    private final BookingSurveyRepository bookingSurveyRepository;
    private final BookingWorkflowService bookingWorkflowService;
    // Phần xếp lịch tính: trùng chuyến, lịch nghỉ, lịch khảo sát và các đơn đã cọc chưa xếp đội
    private final TripCapacityService tripCapacityService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ResourceAvailabilityResponse getAvailability(Integer surveyId, Long userId, LocalDate from, LocalDate to,
                                                        LocalTime startTime, LocalTime endTime) {
        BookingSurvey survey = findMine(surveyId, userId);
        Integer bookingId = survey.getBooking().getId();

        LocalDate today = LocalDate.now(clock);
        LocalDate first = from != null ? from : today;
        LocalDate last = to != null ? to : first.plusDays(DEFAULT_DAYS - 1);
        validate(today, first, last, startTime, endTime);

        List<LocalDate> dates = first.datesUntil(last.plusDays(1)).toList();
        List<Window> windows = dates.stream().map(d -> new Window(
                startTime != null ? d.atTime(startTime) : d.atStartOfDay(),
                endTime != null ? d.atTime(endTime) : d.plusDays(1).atStartOfDay())).toList();
        List<TripCapacity> capacities = tripCapacityService.capacityOf(windows, bookingId);
        List<Day> days = new ArrayList<>();
        for (int i = 0; i < dates.size(); i++) {
            days.add(day(dates.get(i), windows.get(i), capacities.get(i)));
        }

        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        return ResourceAvailabilityResponse.builder()
                .surveyId(surveyId)
                .bookingId(booking.id())
                .desiredStartAt(booking.desiredStartAt())
                .days(days)
                .build();
    }

    private static void validate(LocalDate today, LocalDate first, LocalDate last, LocalTime startTime, LocalTime endTime) {
        if (first.isBefore(today)) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "ngày bắt đầu không được trước hôm nay");
        }
        if (last.isBefore(first)) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        if (ChronoUnit.DAYS.between(first, last) + 1 > MAX_DAYS) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "chỉ xem tối đa " + MAX_DAYS + " ngày một lần");
        }
        if ((startTime == null) != (endTime == null)) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "phải truyền cả giờ bắt đầu và giờ kết thúc");
        }
        if (startTime != null && !endTime.isAfter(startTime)) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "giờ kết thúc phải sau giờ bắt đầu");
        }
    }

    private BookingSurvey findMine(Integer surveyId, Long userId) {
        BookingSurvey survey = bookingSurveyRepository.findById(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
        if (survey.getSurveyorUserId() == null || !survey.getSurveyorUserId().equals(userId)) {
            throw new AppException(ErrorCode.ERR_SURVEY_FORBIDDEN);
        }
        return survey;
    }

    private static Day day(LocalDate date, Window window, TripCapacity capacity) {
        return Day.builder()
                .date(date)
                .windowStart(window.start())
                .windowEnd(window.end())
                .availableStaff(capacity.staff())
                .totalStaff(capacity.totalStaff())
                .vehicles(capacity.vehicles().stream()
                        .map(v -> new VehicleTypeCount(v.vehicleTypeId(), v.vehicleTypeName(), v.available()))
                        .toList())
                .build();
    }
}
