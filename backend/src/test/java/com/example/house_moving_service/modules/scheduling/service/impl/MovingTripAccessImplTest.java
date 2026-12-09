package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovingTripAccessImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 9, 0);
    private static final int BOOKING_ID = 10;
    private static final long LEADER_ID = 9L;

    @Mock
    private MovingScheduleRepository movingScheduleRepository;

    private MovingTripAccessImpl access;

    @BeforeEach
    void setUp() {
        access = new MovingTripAccessImpl(movingScheduleRepository, Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));
    }

    @Test
    @DisplayName("isLeader: thiếu đơn / người → false, không chạy SQL; còn lại theo SQL")
    void testIsLeader() {
        assertThat(access.isLeader(null, LEADER_ID)).isFalse();
        assertThat(access.isLeader(BOOKING_ID, null)).isFalse();
        verify(movingScheduleRepository, never()).isLeaderOfBooking(any(), any());

        when(movingScheduleRepository.isLeaderOfBooking(BOOKING_ID, LEADER_ID)).thenReturn(true);
        assertThat(access.isLeader(BOOKING_ID, LEADER_ID)).isTrue();
    }

    @Test
    @DisplayName("getFieldStage: đọc chuỗi thành enum; đơn chưa có chuyến → 8001")
    void testGetFieldStage() {
        when(movingScheduleRepository.findFieldStageByBookingId(BOOKING_ID)).thenReturn(Optional.of("MATERIALS_PICKED"));
        assertThat(access.getFieldStage(BOOKING_ID)).isEqualTo(FieldStage.MATERIALS_PICKED);

        when(movingScheduleRepository.findFieldStageByBookingId(BOOKING_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> access.getFieldStage(BOOKING_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND);
    }

    @Test
    @DisplayName("markMaterialsPicked: NOT_STARTED → MATERIALS_PICKED với giờ từ Clock")
    void testMarkMaterialsPicked() {
        when(movingScheduleRepository.updateFieldStage(BOOKING_ID, "NOT_STARTED", "MATERIALS_PICKED", NOW)).thenReturn(1);

        access.markMaterialsPicked(BOOKING_ID, LEADER_ID);

        verify(movingScheduleRepository, never()).findFieldStageByBookingId(any());
    }

    @Test
    @DisplayName("markMaterialsPicked: đã MATERIALS_PICKED → không làm gì; đã WORKING → 8002")
    void testMarkMaterialsPicked_NotFromNotStarted() {
        when(movingScheduleRepository.updateFieldStage(BOOKING_ID, "NOT_STARTED", "MATERIALS_PICKED", NOW)).thenReturn(0);

        when(movingScheduleRepository.findFieldStageByBookingId(BOOKING_ID)).thenReturn(Optional.of("MATERIALS_PICKED"));
        access.markMaterialsPicked(BOOKING_ID, LEADER_ID);

        when(movingScheduleRepository.findFieldStageByBookingId(BOOKING_ID)).thenReturn(Optional.of("WORKING"));
        assertThatThrownBy(() -> access.markMaterialsPicked(BOOKING_ID, LEADER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_MOVING_INVALID_STATUS);
    }
}
