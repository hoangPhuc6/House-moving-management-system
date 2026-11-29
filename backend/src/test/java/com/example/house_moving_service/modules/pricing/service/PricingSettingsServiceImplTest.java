package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.request.UpdatePricingSettingsRequest;
import com.example.house_moving_service.modules.pricing.dto.response.PricingSettingsResponse;
import com.example.house_moving_service.modules.pricing.entity.PricingSettings;
import com.example.house_moving_service.modules.pricing.mapper.PricingSettingsMapper;
import com.example.house_moving_service.modules.pricing.mapper.PricingSettingsMapperImpl;
import com.example.house_moving_service.modules.pricing.repository.PricingSettingsRepository;
import com.example.house_moving_service.modules.pricing.service.impl.PricingSettingsProviderImpl;
import com.example.house_moving_service.modules.pricing.service.impl.PricingSettingsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PricingSettingsServiceImplTest {

    @Mock
    private PricingSettingsRepository pricingSettingsRepository;

    private final PricingSettingsMapper mapper = new PricingSettingsMapperImpl();

    private PricingSettingsServiceImpl service;
    private PricingSettingsProviderImpl provider;

    @BeforeEach
    void setUp() {
        service = new PricingSettingsServiceImpl(pricingSettingsRepository, mapper);
        provider = new PricingSettingsProviderImpl(pricingSettingsRepository, mapper);
    }

    private static PricingSettings seeded() {
        return PricingSettings.builder()
                .id(1)
                .depotAddress("120 Cộng Hòa")
                .depotLat(new BigDecimal("10.8016000")).depotLng(new BigDecimal("106.6527000"))
                .serviceRadiusKm(new BigDecimal("20.00")).depositPercent(new BigDecimal("20.00"))
                .laborIncludedHours(new BigDecimal("4.0")).overtimeBlockMinutes(30).waitFreeMinutes(30)
                .rescheduleLockHours(12).customerFaultForfeitPercent(new BigDecimal("50.00"))
                .quoteValidHours(24).claimWindowHours(48).freeSurveyRadiusKm(new BigDecimal("10.00"))
                .build();
    }

    private static UpdatePricingSettingsRequest.UpdatePricingSettingsRequestBuilder request() {
        return UpdatePricingSettingsRequest.builder()
                .depotAddress("  25 Lê Lợi, Quận 1  ")
                .depotLat(new BigDecimal("10.7769000")).depotLng(new BigDecimal("106.7009000"))
                .serviceRadiusKm(new BigDecimal("25")).depositPercent(new BigDecimal("30"))
                .laborIncludedHours(new BigDecimal("3.5")).overtimeBlockMinutes(15).waitFreeMinutes(20)
                .rescheduleLockHours(24).customerFaultForfeitPercent(new BigDecimal("40"))
                .quoteValidHours(48).claimWindowHours(72).freeSurveyRadiusKm(new BigDecimal("12"));
    }

    @Test
    @DisplayName("update: ghi đủ 13 giá trị mới, cắt khoảng trắng địa chỉ, ghi updatedBy và updatedAt")
    void update_writesAllFieldsAndAudit() {
        PricingSettings settings = seeded();
        when(pricingSettingsRepository.findById(1)).thenReturn(Optional.of(settings));
        when(pricingSettingsRepository.save(settings)).thenReturn(settings);
        LocalDateTime before = LocalDateTime.now();

        PricingSettingsResponse res = service.update(request().build(), 7L);

        assertEquals("25 Lê Lợi, Quận 1", res.depotAddress());
        assertEquals(new BigDecimal("10.7769000"), res.depotLat());
        assertEquals(new BigDecimal("106.7009000"), res.depotLng());
        assertEquals(new BigDecimal("25"), res.serviceRadiusKm());
        assertEquals(new BigDecimal("30"), res.depositPercent());
        assertEquals(new BigDecimal("3.5"), res.laborIncludedHours());
        assertEquals(15, res.overtimeBlockMinutes());
        assertEquals(20, res.waitFreeMinutes());
        assertEquals(24, res.rescheduleLockHours());
        assertEquals(new BigDecimal("40"), res.customerFaultForfeitPercent());
        assertEquals(48, res.quoteValidHours());
        assertEquals(72, res.claimWindowHours());
        assertEquals(new BigDecimal("12"), res.freeSurveyRadiusKm());

        assertEquals(1, settings.getId(), "id luôn giữ là 1");
        assertEquals(7, res.updatedBy());
        assertNotNull(res.updatedAt());
        assertTrue(!res.updatedAt().isBefore(before));
    }

    @Test
    @DisplayName("update: không xác định được người sửa → updatedBy để trống, vẫn ghi updatedAt")
    void update_unknownUser() {
        PricingSettings settings = seeded();
        when(pricingSettingsRepository.findById(1)).thenReturn(Optional.of(settings));
        when(pricingSettingsRepository.save(settings)).thenReturn(settings);

        PricingSettingsResponse res = service.update(request().build(), null);

        assertNull(res.updatedBy());
        assertNotNull(res.updatedAt());
    }

    @Test
    @DisplayName("update / get: mất dòng cấu hình → ERR_PRICING_SETTINGS_MISSING, không lưu gì")
    void missingRow() {
        when(pricingSettingsRepository.findById(1)).thenReturn(Optional.empty());

        assertEquals(ErrorCode.ERR_PRICING_SETTINGS_MISSING,
                assertThrows(AppException.class, () -> service.update(request().build(), 7L)).getErrorCode());
        assertEquals(ErrorCode.ERR_PRICING_SETTINGS_MISSING,
                assertThrows(AppException.class, () -> service.get()).getErrorCode());
        assertEquals(ErrorCode.ERR_PRICING_SETTINGS_MISSING,
                assertThrows(AppException.class, () -> provider.get()).getErrorCode());
        verify(pricingSettingsRepository, never()).save(any());
    }

    @Test
    @DisplayName("provider.get: trả bản chụp đủ giá trị cho module khác")
    void provider_returnsSnapshot() {
        when(pricingSettingsRepository.findById(1)).thenReturn(Optional.of(seeded()));

        PricingSettingsSnapshot snapshot = provider.get();

        assertEquals(new BigDecimal("20.00"), snapshot.depositPercent());
        assertEquals(new BigDecimal("4.0"), snapshot.laborIncludedHours());
        assertEquals(24, snapshot.quoteValidHours());
        assertEquals(new BigDecimal("10.00"), snapshot.freeSurveyRadiusKm());
    }
}
