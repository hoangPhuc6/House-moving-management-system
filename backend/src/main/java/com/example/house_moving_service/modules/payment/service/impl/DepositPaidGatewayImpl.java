package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.scheduling.service.DepositPaidGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** Cài đặt điểm mở rộng của scheduling. Chỉ phụ thuộc repository để không tạo vòng bean. */
@Service
@RequiredArgsConstructor
public class DepositPaidGatewayImpl implements DepositPaidGateway {

    private final PaymentRepository paymentRepository;

    @Override
    @Transactional(readOnly = true)
    public BigDecimal findDepositPaid(Integer bookingId) {
        return paymentRepository.sumAmount(bookingId, PaymentType.DEPOSIT, PaymentStatus.SUCCESS);
    }
}
