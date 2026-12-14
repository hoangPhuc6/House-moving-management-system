package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.modules.booking.event.TruckOnlyBookingApprovedEvent;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Điều phối duyệt đơn thuê xe → lập báo giá hệ thống. Lắng nghe đồng bộ (cùng transaction duyệt): lỗi tính giá
 * ném ra làm thao tác duyệt rollback.
 */
@Component
@RequiredArgsConstructor
public class TruckOnlyApprovedQuotationListener {

    private final QuoteService quoteService;

    @EventListener
    public void onTruckOnlyApproved(TruckOnlyBookingApprovedEvent event) {
        quoteService.createSystemQuoteForTruckOnly(event.bookingId(), event.order(), event.route());
    }
}
