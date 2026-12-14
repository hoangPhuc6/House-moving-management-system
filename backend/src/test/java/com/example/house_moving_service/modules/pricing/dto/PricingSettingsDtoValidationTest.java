package com.example.house_moving_service.modules.pricing.dto;

import com.example.house_moving_service.modules.pricing.dto.request.UpdatePricingSettingsRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PricingSettingsDtoValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private static UpdatePricingSettingsRequest.UpdatePricingSettingsRequestBuilder valid() {
        return UpdatePricingSettingsRequest.builder()
                .depotAddress("120 Cộng Hòa, Phường Tân Bình, TP. Hồ Chí Minh")
                .depotLat(new BigDecimal("10.8016000"))
                .depotLng(new BigDecimal("106.6527000"))
                .serviceRadiusKm(new BigDecimal("20"))
                .depositPercent(new BigDecimal("20"))
                .laborIncludedHours(new BigDecimal("4"))
                .overtimeBlockMinutes(30)
                .waitFreeMinutes(30)
                .rescheduleLockHours(12)
                .customerFaultForfeitPercent(new BigDecimal("50"))
                .quoteValidHours(24)
                .claimWindowHours(48)
                .freeSurveyRadiusKm(new BigDecimal("10"));
    }

    private static Set<String> fields(UpdatePricingSettingsRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString)
                .collect(Collectors.toSet());
    }

    @Test
    @DisplayName("Hợp lệ với đúng số trong dữ liệu mẫu")
    void valid_seedValues() {
        assertTrue(fields(valid().build()).isEmpty());
    }

    @Test
    @DisplayName("Thiếu hết trường → báo lỗi đủ 13 trường")
    void missingAllFields() {
        assertEquals(Set.of("depotAddress", "depotLat", "depotLng", "serviceRadiusKm", "depositPercent",
                        "laborIncludedHours", "overtimeBlockMinutes", "waitFreeMinutes", "rescheduleLockHours",
                        "customerFaultForfeitPercent", "quoteValidHours", "claimWindowHours", "freeSurveyRadiusKm"),
                fields(UpdatePricingSettingsRequest.builder().build()));
    }

    @Test
    @DisplayName("Phần trăm cọc và phần trăm giữ cọc: 0 và 100 hợp lệ, ngoài 0–100 → lỗi")
    void percentRange() {
        assertTrue(fields(valid().depositPercent(BigDecimal.ZERO).customerFaultForfeitPercent(new BigDecimal("100")).build()).isEmpty());
        assertTrue(fields(valid().depositPercent(new BigDecimal("100")).customerFaultForfeitPercent(BigDecimal.ZERO).build()).isEmpty());

        assertEquals(Set.of("depositPercent", "customerFaultForfeitPercent"),
                fields(valid().depositPercent(new BigDecimal("100.01")).customerFaultForfeitPercent(new BigDecimal("-1")).build()));
        assertEquals(Set.of("depositPercent", "customerFaultForfeitPercent"),
                fields(valid().depositPercent(new BigDecimal("-0.01")).customerFaultForfeitPercent(new BigDecimal("101")).build()));
    }

    @Test
    @DisplayName("Số giờ và số phút phải > 0: bằng 0 → lỗi từng trường")
    void hoursAndMinutesPositive() {
        assertEquals(Set.of("laborIncludedHours", "overtimeBlockMinutes", "waitFreeMinutes",
                        "rescheduleLockHours", "quoteValidHours", "claimWindowHours"),
                fields(valid().laborIncludedHours(BigDecimal.ZERO).overtimeBlockMinutes(0).waitFreeMinutes(0)
                        .rescheduleLockHours(0).quoteValidHours(0).claimWindowHours(0).build()));
        assertEquals(Set.of("laborIncludedHours", "overtimeBlockMinutes"),
                fields(valid().laborIncludedHours(new BigDecimal("-1")).overtimeBlockMinutes(-30).build()));
    }

    @Test
    @DisplayName("Bán kính phục vụ và bán kính khảo sát phải > 0")
    void radiusPositive() {
        assertEquals(Set.of("serviceRadiusKm", "freeSurveyRadiusKm"),
                fields(valid().serviceRadiusKm(BigDecimal.ZERO).freeSurveyRadiusKm(new BigDecimal("-5")).build()));
        assertTrue(fields(valid().serviceRadiusKm(new BigDecimal("0.5")).freeSurveyRadiusKm(new BigDecimal("0.01")).build()).isEmpty());
    }

    @Test
    @DisplayName("Tọa độ: vĩ độ -90..90, kinh độ -180..180, tối đa 7 chữ số thập phân")
    void coordinates() {
        assertTrue(fields(valid().depotLat(new BigDecimal("90")).depotLng(new BigDecimal("-180")).build()).isEmpty());
        assertTrue(fields(valid().depotLat(new BigDecimal("-90")).depotLng(new BigDecimal("180")).build()).isEmpty());

        assertEquals(Set.of("depotLat", "depotLng"),
                fields(valid().depotLat(new BigDecimal("90.0000001")).depotLng(new BigDecimal("180.5")).build()));
        assertEquals(Set.of("depotLat", "depotLng"),
                fields(valid().depotLat(new BigDecimal("-91")).depotLng(new BigDecimal("-181")).build()));
        assertEquals(Set.of("depotLat"),
                fields(valid().depotLat(new BigDecimal("10.80160001")).build()));
    }

    @Test
    @DisplayName("Địa chỉ bãi xe: rỗng hoặc quá 500 ký tự → lỗi")
    void depotAddress() {
        assertEquals(Set.of("depotAddress"), fields(valid().depotAddress("   ").build()));
        assertEquals(Set.of("depotAddress"), fields(valid().depotAddress("x".repeat(501)).build()));
    }
}
