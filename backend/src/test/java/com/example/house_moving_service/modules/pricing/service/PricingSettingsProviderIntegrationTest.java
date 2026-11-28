package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.request.UpdatePricingSettingsRequest;
import com.example.house_moving_service.modules.pricing.dto.response.PricingSettingsResponse;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Chạy trên DB thật. Module khác chỉ inject PricingSettingsProvider (như class này làm),
 * đọc được dữ liệu mẫu và thấy ngay giá trị Admin vừa sửa.
 */
@SpringBootTest
@Transactional
class PricingSettingsProviderIntegrationTest {

    @Autowired
    private PricingSettingsProvider pricingSettingsProvider;

    @Autowired
    private PricingSettingsService pricingSettingsService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("Module khác đọc qua provider: đúng số trong dữ liệu mẫu")
    void readSeededValues() {
        PricingSettingsSnapshot s = pricingSettingsProvider.get();

        assertEquals("120 Cộng Hòa, Phường Tân Bình, TP. Hồ Chí Minh", s.depotAddress());
        assertEquals(0, new BigDecimal("10.8016").compareTo(s.depotLat()));
        assertEquals(0, new BigDecimal("106.6527").compareTo(s.depotLng()));
        assertEquals(0, new BigDecimal("20").compareTo(s.serviceRadiusKm()));
        assertEquals(0, new BigDecimal("20").compareTo(s.depositPercent()));
        assertEquals(0, new BigDecimal("4").compareTo(s.laborIncludedHours()));
        assertEquals(30, s.overtimeBlockMinutes());
        assertEquals(30, s.waitFreeMinutes());
        assertEquals(12, s.rescheduleLockHours());
        assertEquals(0, new BigDecimal("50").compareTo(s.customerFaultForfeitPercent()));
        assertEquals(24, s.quoteValidHours());
        assertEquals(48, s.claimWindowHours());
        assertEquals(0, new BigDecimal("10").compareTo(s.freeSurveyRadiusKm()));
    }

    @Test
    @DisplayName("Admin sửa xong thì provider trả ngay giá trị mới; updated_by ghi được id tài khoản thật")
    void updateIsVisibleToOtherModules() {
        Long adminId = jdbcTemplate.queryForObject("SELECT MIN(id) FROM users", Long.class);

        PricingSettingsResponse res = pricingSettingsService.update(UpdatePricingSettingsRequest.builder()
                .depotAddress("120 Cộng Hòa, Phường Tân Bình, TP. Hồ Chí Minh")
                .depotLat(new BigDecimal("10.8016000")).depotLng(new BigDecimal("106.6527000"))
                .serviceRadiusKm(new BigDecimal("20")).depositPercent(new BigDecimal("25"))
                .laborIncludedHours(new BigDecimal("4")).overtimeBlockMinutes(30).waitFreeMinutes(30)
                .rescheduleLockHours(12).customerFaultForfeitPercent(new BigDecimal("50"))
                .quoteValidHours(36).claimWindowHours(48).freeSurveyRadiusKm(new BigDecimal("10"))
                .build(), adminId);
        // Đẩy câu UPDATE xuống DB để khóa ngoại updated_by → users được kiểm tra thật
        entityManager.flush();

        PricingSettingsSnapshot s = pricingSettingsProvider.get();
        assertEquals(0, new BigDecimal("25").compareTo(s.depositPercent()));
        assertEquals(36, s.quoteValidHours());
        assertEquals(adminId.intValue(), res.updatedBy());
        assertNotNull(res.updatedAt());
        assertEquals(adminId.intValue(), jdbcTemplate.queryForObject(
                "SELECT updated_by FROM pricing_settings WHERE id = 1", Integer.class));
    }
}
