package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteRevisionService;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateRevisionRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateSettlementRequest;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.service.SurveyCrewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FieldSettlementServiceImplTest {

    private static final int SCHEDULE_ID = 3;
    private static final int BOOKING_ID = 10;
    private static final long LEADER_ID = 9L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 14, 0);

    @Mock private MovingScheduleRepository movingScheduleRepository;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private BookingAuditLogger bookingAuditLogger;
    @Mock private SurveyCrewService surveyCrewService;
    @Mock private QuoteRevisionService quoteRevisionService;

    private FieldSettlementServiceImpl service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        service = new FieldSettlementServiceImpl(movingScheduleRepository, new FieldLeaderGuard(movingScheduleRepository),
                bookingWorkflowService, bookingAuditLogger, surveyCrewService, quoteRevisionService, clock);
        when(movingScheduleRepository.findBookingIdById(SCHEDULE_ID)).thenReturn(Optional.of(BOOKING_ID));
        when(movingScheduleRepository.isLeaderOfBooking(BOOKING_ID, LEADER_ID)).thenReturn(true);
        when(movingScheduleRepository.lockFieldStageById(SCHEDULE_ID)).thenReturn(Optional.of("ARRIVED"));
        when(movingScheduleRepository.findRecordedHours(SCHEDULE_ID, NOW)).thenReturn(Optional.of(new BigDecimal("5.25")));
        Booking booking = mock(Booking.class);
        when(booking.getServiceMode()).thenReturn(ServiceMode.FULL_PACKAGE);
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        givenItems("Không trầy xước");
        when(quoteRevisionService.revise(eq(BOOKING_ID), any(), eq(LEADER_ID), any(), eq(true)))
                .thenReturn(QuotationResponse.builder().id(77).version(2).finalAmount(new BigDecimal("2500000")).build());
    }

    private void givenItems(String dropoffCondition) {
        when(surveyCrewService.getItemsForMoving(BOOKING_ID)).thenReturn(List.of(
                SurveyItemResponse.builder().id(1).itemName("Tủ lạnh").dropoffCondition("Nguyên vẹn").build(),
                SurveyItemResponse.builder().id(2).itemName("Máy giặt").dropoffCondition(dropoffCondition).build()));
    }

    private void assertError(ErrorCode expected) {
        assertThatThrownBy(() -> service.send(SCHEDULE_ID, new CreateSettlementRequest(), LEADER_ID))
                .isInstanceOf(AppException.class).hasFieldOrPropertyWithValue("errorCode", expected);
        verify(quoteRevisionService, never()).revise(any(), any(), any(), any(), anyBoolean());
        verify(bookingAuditLogger, never()).log(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Chưa tới nơi (MOVING) → 8002")
    void notArrived() {
        when(movingScheduleRepository.lockFieldStageById(SCHEDULE_ID)).thenReturn(Optional.of("MOVING"));
        assertError(ErrorCode.ERR_MOVING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Đồng hồ chờ còn chạy → 8016")
    void waitRunning() {
        when(movingScheduleRepository.isWaitRunning(SCHEDULE_ID)).thenReturn(true);
        assertError(ErrorCode.ERR_MOVING_WAIT_RUNNING);
    }

    @Test
    @DisplayName("Đơn trọn gói còn món chưa ghi tình trạng lúc giao → 8018")
    void dropoffIncomplete() {
        givenItems(null);
        assertError(ErrorCode.ERR_MOVING_DROPOFF_INCOMPLETE);
    }

    @Test
    @DisplayName("Đơn thuê xe không cần tình trạng lúc giao")
    void truckOnlySkipsDropoffCheck() {
        Booking booking = mock(Booking.class);
        when(booking.getServiceMode()).thenReturn(ServiceMode.TRUCK_ONLY);
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        givenItems(null);

        service.send(SCHEDULE_ID, new CreateSettlementRequest(), LEADER_ID);

        verify(surveyCrewService, never()).getItemsForMoving(any());
        verify(quoteRevisionService).revise(eq(BOOKING_ID), any(), eq(LEADER_ID), any(), eq(true));
    }

    @Test
    @DisplayName("Gửi thành công → revise(..., true) kèm giờ hệ thống ghi, ghi nhật ký SETTLEMENT_SENT")
    void send() {
        CreateSettlementRequest request = CreateSettlementRequest.builder()
                .note("  Dùng thêm 5 thùng  ")
                .hours(new BigDecimal("6"))
                .hoursReason("Khách nhờ kê lại đồ")
                .quantityChanges(List.of(CreateRevisionRequest.QuantityChangeLine.builder()
                        .lineIndex(4).quantity(new BigDecimal("15")).build()))
                .build();

        QuotationResponse result = service.send(SCHEDULE_ID, request, LEADER_ID);

        ArgumentCaptor<QuoteChanges> changes = ArgumentCaptor.forClass(QuoteChanges.class);
        verify(quoteRevisionService).revise(eq(BOOKING_ID), changes.capture(), eq(LEADER_ID),
                eq("Dùng thêm 5 thùng"), eq(true));
        assertThat(changes.getValue().hours()).isEqualByComparingTo("6");
        assertThat(changes.getValue().recordedHours()).isEqualByComparingTo("5.25");
        assertThat(changes.getValue().hoursReason()).isEqualTo("Khách nhờ kê lại đồ");
        assertThat(changes.getValue().quantityChanges())
                .containsExactly(new QuoteChanges.QuantityChange(4, new BigDecimal("15")));
        assertThat(changes.getValue().workers()).isNull();
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(LEADER_ID), eq(MovingAuditAction.SETTLEMENT_SENT), anyString());
        assertThat(result.getId()).isEqualTo(77);
    }
}
