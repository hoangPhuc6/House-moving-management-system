package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.payment.service.DepositRefundService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Đơn bị hủy thì hoàn / giữ cọc theo cancel_mode (P-08), trong transaction hủy đơn. */
@Component
@RequiredArgsConstructor
public class BookingCancelledPaymentListener {

    private final DepositRefundService depositRefundService;

    @EventListener
    public void onBookingCancelled(BookingCancelledEvent event) {
        depositRefundService.settleOnCancel(event.bookingId(), event.cancelMode(), event.actorUserId(),
                event.reason());
    }
}
