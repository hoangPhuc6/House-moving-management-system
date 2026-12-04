package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Nghe sự kiện hủy đơn để hoàn kho theo phiếu vật tư. Tạm thời không làm gì: phần cấp phát theo chuyến cũ đã bỏ, phiếu
 * vật tư chưa có service.
 */
// TODO(D-03): viết lại theo phiếu vật tư: phiếu PREPARED thì RETURN +issued từng dòng và chuyển CANCELLED;
//  RECEIVED / RETURN_PENDING thì giữ phiếu và log.warn; không có phiếu / RETURNED / CANCELLED thì bỏ qua
@Slf4j
@Component
public class BookingCancelledInventoryListener {

    @EventListener
    public void onBookingCancelled(BookingCancelledEvent event) {
        log.info("Booking id: {} cancelled, inventory listener has nothing to do yet (D-03)", event.bookingId());
    }
}
