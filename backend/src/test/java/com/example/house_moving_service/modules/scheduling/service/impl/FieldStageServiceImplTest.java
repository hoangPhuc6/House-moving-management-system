package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.scheduling.config.MovingProperties;
import com.example.house_moving_service.modules.scheduling.dto.response.FieldStageResponse;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FieldStageServiceImplTest {

    private static final int SCHEDULE_ID = 3;
    private static final int BOOKING_ID = 10;
    private static final long LEADER_ID = 9L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 9, 0);

    @Mock private MovingScheduleRepository movingScheduleRepository;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private BookingAuditLogger bookingAuditLogger;
    @Mock private MaterialSlipLookupService materialSlipLookupService;
    @Mock private QuotationLookupService quotationLookupService;

    private FieldStageServiceImpl service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        service = new FieldStageServiceImpl(movingScheduleRepository, new FieldLeaderGuard(movingScheduleRepository),
                bookingWorkflowService, bookingAuditLogger, materialSlipLookupService, quotationLookupService,
                new MovingProperties(), clock);
        when(movingScheduleRepository.findScheduledStartAt(SCHEDULE_ID)).thenReturn(Optional.of(NOW));
        when(movingScheduleRepository.findBookingIdById(SCHEDULE_ID)).thenReturn(Optional.of(BOOKING_ID));
        when(movingScheduleRepository.isLeaderOfBooking(BOOKING_ID, LEADER_ID)).thenReturn(true);
        when(movingScheduleRepository.updateFieldStage(eq(BOOKING_ID), anyString(), anyString(), eq(NOW))).thenReturn(1);
        givenStage(FieldStage.MATERIALS_PICKED);
        givenBooking(BookingStatus.ASSIGNED);
    }

    private void givenStage(FieldStage stage) {
        when(movingScheduleRepository.lockFieldStageById(SCHEDULE_ID)).thenReturn(Optional.of(stage.name()));
    }

    private void givenBooking(BookingStatus status) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).status(status).build());
    }

    private void assertError(FieldStage to, ErrorCode expected) {
        assertThatThrownBy(() -> service.advance(SCHEDULE_ID, to, LEADER_ID))
                .isInstanceOf(AppException.class).hasFieldOrPropertyWithValue("errorCode", expected);
        verify(movingScheduleRepository, never()).updateFieldStage(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Sai bước (MATERIALS_PICKED → ARRIVED, ARRIVED → HANDED_OVER) → 8002")
    void invalidStep() {
        assertError(FieldStage.ARRIVED, ErrorCode.ERR_MOVING_INVALID_STATUS);
        givenStage(FieldStage.ARRIVED);
        givenBooking(BookingStatus.IN_TRANSIT);
        assertError(FieldStage.HANDED_OVER, ErrorCode.ERR_MOVING_INVALID_STATUS);
    }

    @Test
    @DisplayName("NOT_STARTED → WORKING khi đơn có phiếu vật tư → 8002 (phải nhận vật tư trước)")
    void notStartedWithSlip() {
        givenStage(FieldStage.NOT_STARTED);
        when(materialSlipLookupService.hasSlip(BOOKING_ID)).thenReturn(true);
        assertError(FieldStage.WORKING, ErrorCode.ERR_MOVING_INVALID_STATUS);
        verify(movingScheduleRepository, never()).markActualStart(any(), any());
    }

    @Test
    @DisplayName("Còn bản phát sinh chờ khách → 8015")
    void pendingRevision() {
        when(quotationLookupService.hasPendingRevision(BOOKING_ID)).thenReturn(true);
        assertError(FieldStage.WORKING, ErrorCode.ERR_MOVING_PENDING_ADJUSTMENT);
    }

    @Test
    @DisplayName("Đồng hồ chờ đang chạy → 8016")
    void waitRunning() {
        when(movingScheduleRepository.isWaitRunning(SCHEDULE_ID)).thenReturn(true);
        assertError(FieldStage.WORKING, ErrorCode.ERR_MOVING_WAIT_RUNNING);
    }

    @Test
    @DisplayName("Đơn không còn IN_TRANSIT (đã hủy) → không chuyển MOVING được (8006)")
    void bookingNotInTransit() {
        givenStage(FieldStage.WORKING);
        givenBooking(BookingStatus.CANCELLED);
        assertError(FieldStage.MOVING, ErrorCode.ERR_MOVING_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Sang WORKING → ghi actual_start_at, đổi field_stage, đơn ASSIGNED → IN_TRANSIT")
    void startWorking() {
        FieldStageResponse response = service.advance(SCHEDULE_ID, FieldStage.WORKING, LEADER_ID);

        verify(movingScheduleRepository).markActualStart(SCHEDULE_ID, NOW);
        verify(movingScheduleRepository).updateFieldStage(BOOKING_ID, "MATERIALS_PICKED", "WORKING", NOW);
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.IN_TRANSIT), eq(LEADER_ID),
                eq("FIELD_STAGE:WORKING"), anyString());
        verify(bookingAuditLogger, never()).log(any(), any(), any(), any());
        assertThat(response.getFieldStage()).isEqualTo(FieldStage.WORKING);
        assertThat(response.getBookingStatus()).isEqualTo(BookingStatus.IN_TRANSIT);
    }

    @Test
    @DisplayName("Bắt đầu sớm quá 60 phút so với giờ hẹn → 8005, không ghi actual_start_at")
    void startTooEarly() {
        when(movingScheduleRepository.findScheduledStartAt(SCHEDULE_ID)).thenReturn(Optional.of(NOW.plusMinutes(61)));
        assertError(FieldStage.WORKING, ErrorCode.ERR_MOVING_INVALID_TIME);
        verify(movingScheduleRepository, never()).markActualStart(any(), any());
    }

    @Test
    @DisplayName("Bắt đầu sớm đúng 60 phút hoặc trễ so với giờ hẹn → được")
    void startWithinLimitOrLate() {
        when(movingScheduleRepository.findScheduledStartAt(SCHEDULE_ID))
                .thenReturn(Optional.of(NOW.plusMinutes(60)), Optional.of(NOW.minusDays(1)));
        service.advance(SCHEDULE_ID, FieldStage.WORKING, LEADER_ID);
        service.advance(SCHEDULE_ID, FieldStage.WORKING, LEADER_ID);
        verify(movingScheduleRepository, times(2)).markActualStart(SCHEDULE_ID, NOW);
    }

    @Test
    @DisplayName("NOT_STARTED → WORKING khi đơn không có phiếu vật tư → được")
    void notStartedWithoutSlip() {
        givenStage(FieldStage.NOT_STARTED);
        service.advance(SCHEDULE_ID, FieldStage.WORKING, LEADER_ID);
        verify(movingScheduleRepository).updateFieldStage(BOOKING_ID, "NOT_STARTED", "WORKING", NOW);
    }

    @Test
    @DisplayName("MOVING → ARRIVED → chỉ ghi nhật ký, không đổi trạng thái đơn")
    void arrive() {
        givenStage(FieldStage.MOVING);
        givenBooking(BookingStatus.IN_TRANSIT);

        service.advance(SCHEDULE_ID, FieldStage.ARRIVED, LEADER_ID);

        verify(movingScheduleRepository).updateFieldStage(BOOKING_ID, "MOVING", "ARRIVED", NOW);
        verify(movingScheduleRepository, never()).markActualStart(any(), any());
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(LEADER_ID), eq("FIELD_STAGE:ARRIVED"), anyString());
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
    }
}
