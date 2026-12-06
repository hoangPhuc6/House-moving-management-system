package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MaterialSlipLookupServiceImpl implements MaterialSlipLookupService {

    private final MaterialSlipRepository slipRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean isSlipReturned(Integer bookingId) {
        return bookingId != null && slipRepository.existsByBookingIdAndStatus(bookingId, MaterialSlipStatus.RETURNED);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasSlip(Integer bookingId) {
        return bookingId != null && slipRepository.existsByBookingId(bookingId);
    }
}
