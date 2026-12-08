package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.scheduling.dto.request.AvailabilityQuery;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingStaffAvailabilityResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleQueryService;
import com.example.house_moving_service.modules.survey.dto.response.ResourceAvailabilityResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.impl.SurveyResourceAvailabilityServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SurveyResourceAvailabilityServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    private static final Long SURVEYOR = 5L;

    @Mock private BookingSurveyRepository bookingSurveyRepository;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private MovingScheduleQueryService movingScheduleQueryService;

    private SurveyResourceAvailabilityServiceImpl service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atTime(9, 0).atZone(ZONE).toInstant(), ZONE);
        service = new SurveyResourceAvailabilityServiceImpl(bookingSurveyRepository, bookingWorkflowService,
                movingScheduleQueryService, clock);

        BookingSurvey survey = BookingSurvey.builder().id(30).booking(Booking.builder().id(1).build()).build();
        ReflectionTestUtils.setField(survey, "surveyorUserId", SURVEYOR);
        when(bookingSurveyRepository.findById(30)).thenReturn(Optional.of(survey));
        when(bookingWorkflowService.getSnapshot(1)).thenReturn(BookingSnapshot.builder().id(1)
                .desiredStartAt(LocalDateTime.of(2026, 12, 12, 8, 0)).build());
        when(movingScheduleQueryService.findStaffAvailability(any())).thenReturn(List.of(
                staff(1L, true), staff(2L, false), staff(3L, true)));
        when(movingScheduleQueryService.findAvailableVehicles(any())).thenReturn(List.of(
                vehicle(11, 2, "Xe 2 tấn"), vehicle(12, 1, "Xe 1 tấn"), vehicle(13, 2, "Xe 2 tấn")));
    }

    private static MovingStaffAvailabilityResponse staff(Long userId, boolean available) {
        return MovingStaffAvailabilityResponse.builder().userId(userId).available(available).build();
    }

    private static VehicleResponse vehicle(int id, int typeId, String typeName) {
        return VehicleResponse.builder().id(id).vehicleTypeId(typeId).vehicleTypeName(typeName).build();
    }

    private void assertInvalid(LocalDate from, LocalDate to, LocalTime start, LocalTime end) {
        assertThatThrownBy(() -> service.getAvailability(30, SURVEYOR, from, to, start, end))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_INVALID_DATE);
    }

    @Test
    @DisplayName("Không truyền ngày, giờ: 7 ngày từ hôm nay, mỗi ngày xét cả ngày; đếm người rảnh, gom xe theo loại")
    void defaults_WholeDayForAWeek() {
        ResourceAvailabilityResponse response = service.getAvailability(30, SURVEYOR, null, null, null, null);

        assertThat(response.desiredStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 12, 8, 0));
        assertThat(response.days()).hasSize(7);
        ResourceAvailabilityResponse.Day first = response.days().getFirst();
        assertThat(first.date()).isEqualTo(TODAY);
        assertThat(first.windowStart()).isEqualTo(TODAY.atStartOfDay());
        assertThat(first.windowEnd()).isEqualTo(TODAY.plusDays(1).atStartOfDay());
        assertThat(first.availableStaff()).isEqualTo(2);
        assertThat(first.totalStaff()).isEqualTo(3);
        assertThat(first.vehicles()).containsExactly(
                new ResourceAvailabilityResponse.VehicleTypeCount(1, "Xe 1 tấn", 1),
                new ResourceAvailabilityResponse.VehicleTypeCount(2, "Xe 2 tấn", 2));
        verify(movingScheduleQueryService, times(7)).findStaffAvailability(any());
    }

    @Test
    @DisplayName("Có giờ: hỏi phần xếp lịch đúng khung [ngày + giờ bắt đầu, ngày + giờ kết thúc)")
    void withTime_QueriesWindow() {
        LocalDate day = TODAY.plusDays(2);
        service.getAvailability(30, SURVEYOR, day, day, LocalTime.of(7, 0), LocalTime.of(12, 0));

        ArgumentCaptor<AvailabilityQuery> query = ArgumentCaptor.forClass(AvailabilityQuery.class);
        verify(movingScheduleQueryService).findAvailableVehicles(query.capture());
        assertThat(query.getValue().getStart()).isEqualTo(day.atTime(7, 0));
        assertThat(query.getValue().getEnd()).isEqualTo(day.atTime(12, 0));
    }

    @Test
    @DisplayName("Không phải người khảo sát của lịch → 5011, không hỏi phần xếp lịch")
    void notSurveyor_Forbidden() {
        assertThatThrownBy(() -> service.getAvailability(30, 99L, null, null, null, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_FORBIDDEN);
        verify(movingScheduleQueryService, never()).findStaffAvailability(any());
    }

    @Test
    @DisplayName("Khoảng ngày, giờ sai → 5010: trước hôm nay, to trước from, quá 14 ngày, thiếu một đầu giờ, giờ kết thúc không sau giờ bắt đầu")
    void invalidRange() {
        assertInvalid(TODAY.minusDays(1), null, null, null);
        assertInvalid(TODAY.plusDays(3), TODAY.plusDays(2), null, null);
        assertInvalid(TODAY, TODAY.plusDays(14), null, null);
        assertInvalid(TODAY, TODAY, LocalTime.of(7, 0), null);
        assertInvalid(TODAY, TODAY, LocalTime.of(12, 0), LocalTime.of(12, 0));
    }
}
