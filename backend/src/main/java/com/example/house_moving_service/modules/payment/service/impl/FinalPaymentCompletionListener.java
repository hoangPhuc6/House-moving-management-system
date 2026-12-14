package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.modules.inventory.event.MaterialSlipReturnedEvent;
import com.example.house_moving_service.modules.payment.service.FinalPaymentService;
import com.example.house_moving_service.modules.scheduling.event.HandoverConfirmedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Xét chuyển đơn COMPLETED khi điều kiện còn lại vừa đủ, trong transaction của thao tác phát sự kiện:
 * phiếu vật tư được kiểm nhận (đã thu đủ từ trước), hoặc khách xác nhận quyết toán (cọc đã đủ trả hết).
 * Thu đủ tiền thì FinalPaymentService tự xét, không qua đây.
 */
@Component
@RequiredArgsConstructor
public class FinalPaymentCompletionListener {

    private final FinalPaymentService finalPaymentService;

    @EventListener
    public void onSlipReturned(MaterialSlipReturnedEvent event) {
        finalPaymentService.tryComplete(event.bookingId(), event.actorUserId());
    }

    @EventListener
    public void onHandoverConfirmed(HandoverConfirmedEvent event) {
        finalPaymentService.tryComplete(event.bookingId(), event.actorUserId());
    }
}
