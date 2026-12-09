package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Đơn bị hủy thì trả xe và người của chuyến: mọi phân công chưa CANCELLED → CANCELLED, để xe / nhân viên không còn bị
 * tính là bận khi kiểm tra trùng lịch; ghi một dòng [CANCEL] vào note của chuyến. Theo schema v4 chuyến không có trạng
 * thái riêng (trạng thái chuyến = bookings.status + field_stage), nên không đọc entity MovingSchedule (còn map cột
 * status của schema cũ) mà ghi bằng native SQL. Không khóa dòng chuyến: không tạo thứ tự khóa đơn → chuyến ngược với
 * các thao tác của Leader (chuyến → đơn). Đơn chưa có chuyến thì không làm gì.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingCancelledMovingListener {

    private final MovingScheduleRepository movingScheduleRepository;
    private final Clock clock;

    @EventListener
    @Transactional(rollbackFor = Exception.class)
    public void onBookingCancelled(BookingCancelledEvent event) {
        LocalDateTime now = LocalDateTime.now(clock);
        int staff = movingScheduleRepository.cancelStaffAssignmentsOfBooking(event.bookingId(), now);
        int vehicles = movingScheduleRepository.cancelVehicleAssignmentsOfBooking(event.bookingId(), now);
        if (staff + vehicles > 0) {
            String reason = event.reason() != null && !event.reason().isBlank()
                    ? "Đơn hàng bị hủy: " + event.reason().trim()
                    : "Đơn hàng bị hủy";
            String actor = event.actorUserId() != null ? "user#" + event.actorUserId() : "system";
            movingScheduleRepository.appendNoteByBookingId(event.bookingId(),
                    "[" + now.format(MovingSchedule.NOTE_TIME_FORMAT) + "][" + MovingScheduleCancellation.TAG_CANCEL
                            + "][" + actor + "] " + reason, now);
        }
        log.info("Booking id: {} cancelled, released {} staff / {} vehicle assignment(s)",
                event.bookingId(), staff, vehicles);
    }
}
