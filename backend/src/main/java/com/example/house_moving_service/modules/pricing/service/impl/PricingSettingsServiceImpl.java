package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.request.UpdatePricingSettingsRequest;
import com.example.house_moving_service.modules.pricing.dto.response.PricingSettingsResponse;
import com.example.house_moving_service.modules.pricing.entity.PricingSettings;
import com.example.house_moving_service.modules.pricing.mapper.PricingSettingsMapper;
import com.example.house_moving_service.modules.pricing.repository.PricingSettingsRepository;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class PricingSettingsServiceImpl implements PricingSettingsService {

    private final PricingSettingsRepository pricingSettingsRepository;
    private final PricingSettingsMapper pricingSettingsMapper;

    @Override
    @Transactional(readOnly = true)
    public PricingSettingsResponse get() {
        return pricingSettingsMapper.toResponse(findOrThrow());
    }

    @Override
    @Transactional
    public PricingSettingsResponse update(UpdatePricingSettingsRequest request, Long updatedBy) {
        PricingSettings settings = findOrThrow();

        pricingSettingsMapper.update(request, settings);
        settings.setDepotAddress(request.getDepotAddress().trim());
        settings.setUpdatedBy(updatedBy == null ? null : Math.toIntExact(updatedBy));
        settings.setUpdatedAt(LocalDateTime.now());

        PricingSettings saved = pricingSettingsRepository.save(settings);
        log.info("Pricing settings updated by user id={}", updatedBy);
        return pricingSettingsMapper.toResponse(saved);
    }

    private PricingSettings findOrThrow() {
        return pricingSettingsRepository.findById(PricingSettings.SINGLETON_ID)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICING_SETTINGS_MISSING));
    }
}
