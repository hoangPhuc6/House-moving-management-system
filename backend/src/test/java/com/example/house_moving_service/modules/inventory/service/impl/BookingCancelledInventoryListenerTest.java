package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

// TODO(D-03): viết lại đủ 5 trường hợp theo trạng thái phiếu vật tư
class BookingCancelledInventoryListenerTest {

    @Test
    @DisplayName("Tạm thời listener không làm gì khi đơn bị hủy (chờ D-03)")
    void doesNothingYet() {
        BookingCancelledInventoryListener listener = new BookingCancelledInventoryListener();

        assertThatCode(() -> listener.onBookingCancelled(new BookingCancelledEvent(7, 3L, "khách đổi ý")))
                .doesNotThrowAnyException();
    }
}
