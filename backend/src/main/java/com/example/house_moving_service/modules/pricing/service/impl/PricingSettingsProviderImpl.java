package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.entity.PricingSettings;
import com.example.house_moving_service.modules.pricing.mapper.PricingSettingsMapper;
import com.example.house_moving_service.modules.pricing.repository.PricingSettingsRepository;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PricingSettingsProviderImpl implements PricingSettingsProvider {

    private final PricingSettingsRepository pricingSettingsRepository;
    private final PricingSettingsMapper pricingSettingsMapper;

    // Chưa cache: chỉ 1 dòng đọc theo khóa chính, và Admin sửa xong thì module khác thấy ngay
    @Override
    @Transactional(readOnly = true)
    public PricingSettingsSnapshot get() {
        return pricingSettingsRepository.findById(PricingSettings.SINGLETON_ID)
                .map(pricingSettingsMapper::toSnapshot)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICING_SETTINGS_MISSING));
    }
}
