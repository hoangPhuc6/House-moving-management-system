package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.event.BookingExpiredEvent;
import com.example.house_moving_service.modules.payment.service.DepositRefundService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Đơn bị hủy thì hoàn / giữ cọc theo cancel_mode (P-08); đơn hết hạn thì trả lại tiền khách đã chuyển mà chưa đủ cọc.
 * Chạy trong transaction của thao tác phát sự kiện.
 */
@Component
@RequiredArgsConstructor
public class BookingCancelledPaymentListener {

    private final DepositRefundService depositRefundService;

    @EventListener
    public void onBookingCancelled(BookingCancelledEvent event) {
        depositRefundService.settleOnCancel(event.bookingId(), event.cancelMode(), event.actorUserId(),
                event.reason());
    }

    @EventListener
    public void onBookingExpired(BookingExpiredEvent event) {
        depositRefundService.returnOnExpire(event.bookingId());
    }
}
