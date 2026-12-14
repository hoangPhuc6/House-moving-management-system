package com.example.house_moving_service.modules.inventory.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import lombok.Builder;

import java.time.LocalDateTime;

/** Đơn trọn gói đã đủ điều kiện mà chưa có phiếu vật tư. */
@Builder
public record PendingSlipBookingResponse(
        Integer bookingId,
        String bookingCode,
        BookingStatus status,
        LocalDateTime desiredStartAt,
        String contactName
) {
}
