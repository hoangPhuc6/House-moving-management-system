package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.scheduling.dto.request.AvailabilityQuery;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingStaffAvailabilityResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleQueryService;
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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SurveyResourceAvailabilityServiceImpl implements SurveyResourceAvailabilityService {

    private static final int DEFAULT_DAYS = 7;

    private final BookingSurveyRepository bookingSurveyRepository;
    private final BookingWorkflowService bookingWorkflowService;
    // Xe / nhân viên rảnh theo khung giờ: phần xếp lịch tính (trùng chuyến, trùng lịch khảo sát)
    private final MovingScheduleQueryService movingScheduleQueryService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ResourceAvailabilityResponse getAvailability(Integer surveyId, Long userId, LocalDate from, LocalDate to,
                                                        LocalTime startTime, LocalTime endTime) {
        BookingSurvey survey = bookingSurveyRepository.findById(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
        if (survey.getSurveyorUserId() == null || !survey.getSurveyorUserId().equals(userId)) {
            throw new AppException(ErrorCode.ERR_SURVEY_FORBIDDEN);
        }

        LocalDate today = LocalDate.now(clock);
        LocalDate first = from != null ? from : today;
        LocalDate last = to != null ? to : first.plusDays(DEFAULT_DAYS - 1);
        validate(today, first, last, startTime, endTime);

        List<Day> days = new ArrayList<>();
        for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
            days.add(day(date, startTime, endTime));
        }

        BookingSnapshot booking = bookingWorkflowService.getSnapshot(survey.getBooking().getId());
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

    private Day day(LocalDate date, LocalTime startTime, LocalTime endTime) {
        LocalDateTime windowStart = startTime != null ? date.atTime(startTime) : date.atStartOfDay();
        LocalDateTime windowEnd = endTime != null ? date.atTime(endTime) : date.plusDays(1).atStartOfDay();
        AvailabilityQuery query = AvailabilityQuery.builder().start(windowStart).end(windowEnd).build();

        List<MovingStaffAvailabilityResponse> staff = movingScheduleQueryService.findStaffAvailability(query);
        Map<Integer, VehicleTypeCount> byType = new LinkedHashMap<>();
        for (VehicleResponse vehicle : movingScheduleQueryService.findAvailableVehicles(query)) {
            byType.merge(vehicle.vehicleTypeId(),
                    new VehicleTypeCount(vehicle.vehicleTypeId(), vehicle.vehicleTypeName(), 1),
                    (a, b) -> new VehicleTypeCount(a.vehicleTypeId(), a.vehicleTypeName(), a.available() + 1));
        }

        return Day.builder()
                .date(date)
                .windowStart(windowStart)
                .windowEnd(windowEnd)
                .availableStaff((int) staff.stream().filter(MovingStaffAvailabilityResponse::available).count())
                .totalStaff(staff.size())
                .vehicles(byType.values().stream()
                        .sorted(Comparator.comparing(VehicleTypeCount::vehicleTypeId))
                        .toList())
                .build();
    }
}
