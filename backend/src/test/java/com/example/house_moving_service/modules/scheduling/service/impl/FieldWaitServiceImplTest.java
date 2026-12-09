package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.engine.SampleOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
import com.example.house_moving_service.modules.scheduling.dto.response.WaitStatusResponse;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FieldWaitServiceImplTest {

    private static final int SCHEDULE_ID = 3;
    private static final int BOOKING_ID = 10;
    private static final long LEADER_ID = 9L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 10, 0);

    @Mock private MovingScheduleRepository movingScheduleRepository;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private BookingAuditLogger bookingAuditLogger;
    @Mock private PriceBookLoader priceBookLoader;

    private FieldWaitServiceImpl service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        service = new FieldWaitServiceImpl(movingScheduleRepository, new FieldLeaderGuard(movingScheduleRepository),
                bookingWorkflowService, bookingAuditLogger, priceBookLoader, clock);
        when(movingScheduleRepository.findBookingIdById(SCHEDULE_ID)).thenReturn(Optional.of(BOOKING_ID));
        when(movingScheduleRepository.isLeaderOfBooking(BOOKING_ID, LEADER_ID)).thenReturn(true);
        when(bookingWorkflowService.getSnapshot(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).status(BookingStatus.ASSIGNED).build());
        // Bảng giá mẫu: 30 phút miễn phí, WAIT_FEE 150.000 / giờ
        when(priceBookLoader.load()).thenReturn(SampleOrder.priceBook());
        givenStage("NOT_STARTED");
        givenState(false, 0, 0, BigDecimal.ZERO);
    }

    private void givenStage(String stage) {
        when(movingScheduleRepository.lockFieldStageById(SCHEDULE_ID)).thenReturn(Optional.of(stage));
    }

    private void givenState(boolean running, int runningMinutes, int waitingMinutes, BigDecimal fee) {
        when(movingScheduleRepository.findWaitState(SCHEDULE_ID, NOW)).thenReturn(Optional.of(state(
                running, runningMinutes, waitingMinutes, fee)));
    }

    private static MovingScheduleRepository.WaitState state(boolean running, int runningMinutes, int waitingMinutes,
                                                            BigDecimal fee) {
        return new MovingScheduleRepository.WaitState() {
            @Override public Boolean getRunning() { return running; }
            @Override public Integer getRunningMinutes() { return runningMinutes; }
            @Override public Integer getWaitingMinutes() { return waitingMinutes; }
            @Override public BigDecimal getWaitFee() { return fee; }
        };
    }

    /** Bảng giá mẫu nhưng dịch vụ WAIT_FEE đã bị Admin tắt. */
    private static PriceBook bookWithWaitFeeInactive() {
        PriceBook book = SampleOrder.priceBook();
        List<ServicePrice> services = book.servicesById().values().stream()
                .map(s -> "WAIT_FEE".equals(s.code())
                        ? ServicePrice.builder().id(s.id()).code(s.code()).name(s.name()).unit(s.unit())
                                .price(s.price()).typeCode(s.typeCode()).active(false).build()
                        : s)
                .toList();
        return PriceBook.of(book.settings(), services, book.vehicleTypesById().values());
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class).hasFieldOrPropertyWithValue("errorCode", expected);
    }

    @Test
    @DisplayName("Không phải Leader → 8004 cho cả xem, bắt đầu, dừng; không ghi gì")
    void notLeader() {
        when(movingScheduleRepository.isLeaderOfBooking(BOOKING_ID, LEADER_ID)).thenReturn(false);

        assertError(() -> service.get(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        assertError(() -> service.start(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        assertError(() -> service.stop(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        verify(movingScheduleRepository, never()).startWait(any(), any());
        verify(movingScheduleRepository, never()).stopWait(any(), any());
    }

    @Test
    @DisplayName("Chuyến không tồn tại → 8001")
    void scheduleNotFound() {
        when(movingScheduleRepository.findBookingIdById(SCHEDULE_ID)).thenReturn(Optional.empty());

        assertError(() -> service.start(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"WORKING", "MOVING", "HANDED_OVER"})
    @DisplayName("Đang bốc, đang chạy hay đã bàn giao mà bắt đầu chờ → 8002, không bật đồng hồ")
    void start_WrongStage(String stage) {
        givenStage(stage);

        assertError(() -> service.start(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_INVALID_STATUS);
        verify(movingScheduleRepository, never()).startWait(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"NOT_STARTED", "MATERIALS_PICKED", "ARRIVED"})
    @DisplayName("Chờ ở điểm đi hoặc điểm đến → bật đồng hồ, ghi nhật ký WAIT_STARTED")
    void start_Ok(String stage) {
        givenStage(stage);
        when(movingScheduleRepository.startWait(SCHEDULE_ID, NOW)).thenReturn(1);
        givenState(true, 0, 0, BigDecimal.ZERO);

        WaitStatusResponse result = service.start(SCHEDULE_ID, LEADER_ID);

        assertThat(result.running()).isTrue();
        assertThat(result.freeMinutes()).isEqualTo(30);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(LEADER_ID), eq(MovingAuditAction.WAIT_STARTED), anyString());
    }

    @Test
    @DisplayName("Đơn đã xong (COMPLETED) → 8006 cho cả bắt đầu lẫn dừng")
    void start_BookingNotActive() {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).status(BookingStatus.COMPLETED).build());

        assertError(() -> service.start(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_BOOKING_INVALID_STATUS);
        assertError(() -> service.stop(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Đã bàn giao (PENDING_PAYMENT_OR_CLAIM): không bắt đầu chờ được (8006) nhưng dừng được, phí vẫn được tính")
    void handedOver_StopStillAllowed() {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(
                BookingSnapshot.builder().id(BOOKING_ID).status(BookingStatus.PENDING_PAYMENT_OR_CLAIM).build());
        givenStage("HANDED_OVER");
        when(movingScheduleRepository.stopWait(SCHEDULE_ID, NOW)).thenReturn(1);
        givenState(false, 0, 50, new BigDecimal("50000"));

        assertError(() -> service.start(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_BOOKING_INVALID_STATUS);
        service.stop(SCHEDULE_ID, LEADER_ID);

        verify(movingScheduleRepository).updateWaitFee(eq(SCHEDULE_ID),
                argThat(fee -> fee.compareTo(new BigDecimal("50000")) == 0));
    }

    @Test
    @DisplayName("WAIT_FEE bị tắt, tổng vượt phần miễn phí → vẫn dừng được, ghi phí 0 (không thu)")
    void stop_WaitFeeInactive() {
        when(priceBookLoader.load()).thenReturn(bookWithWaitFeeInactive());
        when(movingScheduleRepository.stopWait(SCHEDULE_ID, NOW)).thenReturn(1);
        givenState(false, 0, 50, BigDecimal.ZERO);

        WaitStatusResponse result = service.stop(SCHEDULE_ID, LEADER_ID);

        verify(movingScheduleRepository).updateWaitFee(eq(SCHEDULE_ID), argThat(fee -> fee.signum() == 0));
        assertThat(result.running()).isFalse();
        assertThat(result.estimatedFee()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Bắt đầu khi đồng hồ đang chạy → 8016; dừng khi chưa chạy → 8017, không tính phí")
    void runningConflicts() {
        when(movingScheduleRepository.startWait(SCHEDULE_ID, NOW)).thenReturn(0);
        when(movingScheduleRepository.stopWait(SCHEDULE_ID, NOW)).thenReturn(0);

        assertError(() -> service.start(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_WAIT_RUNNING);
        assertError(() -> service.stop(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_WAIT_NOT_RUNNING);
        verify(movingScheduleRepository, never()).updateWaitFee(any(), any());
    }

    @Test
    @DisplayName("Dừng ở bước nào cũng được: tổng 50 phút → ghi phí chờ 50.000 (30 phút miễn phí), nhật ký WAIT_STOPPED")
    void stop_RecomputesFee() {
        givenStage("WORKING");
        when(movingScheduleRepository.stopWait(SCHEDULE_ID, NOW)).thenReturn(1);
        givenState(false, 0, 50, new BigDecimal("50000"));

        WaitStatusResponse result = service.stop(SCHEDULE_ID, LEADER_ID);

        verify(movingScheduleRepository).updateWaitFee(eq(SCHEDULE_ID),
                argThat(fee -> fee.compareTo(new BigDecimal("50000")) == 0));
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(LEADER_ID), eq(MovingAuditAction.WAIT_STOPPED),
                argThat(detail -> detail.contains("50 phút") && detail.contains("50.000")));
        assertThat(result.running()).isFalse();
        assertThat(result.waitingMinutes()).isEqualTo(50);
    }

    @Test
    @DisplayName("Tổng 25 phút (trong 30 phút miễn phí) → phí chờ 0")
    void stop_WithinFreeMinutes() {
        when(movingScheduleRepository.stopWait(SCHEDULE_ID, NOW)).thenReturn(1);
        givenState(false, 0, 25, BigDecimal.ZERO);

        service.stop(SCHEDULE_ID, LEADER_ID);

        verify(movingScheduleRepository).updateWaitFee(eq(SCHEDULE_ID), argThat(fee -> fee.signum() == 0));
    }

    @Test
    @DisplayName("Xem: đồng hồ đang chạy, số phút lần đang chạy, tổng đã chờ, phí đã ghi và phí tạm tính gồm lần đang chạy")
    void get_ReturnsState() {
        givenState(true, 12, 40, new BigDecimal("25000"));

        WaitStatusResponse result = service.get(SCHEDULE_ID, LEADER_ID);

        // Tạm tính trên 40 + 12 = 52 phút: (52 − 30) × 150.000 / 60 = 55.000
        assertThat(result).isEqualTo(new WaitStatusResponse(true, 12, 40, new BigDecimal("25000"),
                new BigDecimal("55000"), 30));
    }

    @Test
    @DisplayName("Clock cố định: dùng đúng thời điểm của Clock khi bật đồng hồ")
    void start_UsesClock() {
        when(movingScheduleRepository.startWait(SCHEDULE_ID, NOW)).thenReturn(1);

        service.start(SCHEDULE_ID, LEADER_ID);

        verify(movingScheduleRepository).startWait(SCHEDULE_ID, NOW);
    }
}
