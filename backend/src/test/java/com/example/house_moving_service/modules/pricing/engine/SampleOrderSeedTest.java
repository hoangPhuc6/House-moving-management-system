package com.example.house_moving_service.modules.pricing.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Chạy trên DB thật: bảng giá trong V2__seed.sql phải đúng số đơn mẫu đặc tả dùng,
 * để khi engine đọc bảng giá từ DB thì tính ra đúng 2.188.000.
 * Đọc thẳng bằng SQL để không phụ thuộc entity.
 */
@SpringBootTest
class SampleOrderSeedTest {

    @Autowired
    private JdbcTemplate jdbc;

    private BigDecimal servicePriceByCode(String code) {
        return jdbc.queryForObject("SELECT base_price FROM services WHERE code = ?", BigDecimal.class, code);
    }

    private BigDecimal servicePriceByName(String name) {
        return jdbc.queryForObject("SELECT base_price FROM services WHERE name = ?", BigDecimal.class, name);
    }

    private static void assertSame(BigDecimal expected, BigDecimal actual, String what) {
        assertEquals(0, expected.compareTo(actual), what + ": mong đợi " + expected + ", DB có " + actual);
    }

    @Test
    @DisplayName("Cấu hình giá mẫu: bán kính 20 km, cọc 20%, nhân công đã gồm 2 giờ")
    void pricingSettings() {
        var row = jdbc.queryForMap("SELECT service_radius_km, deposit_percent, labor_included_hours FROM pricing_settings WHERE id = 1");
        assertSame(SampleOrder.SERVICE_RADIUS_KM, (BigDecimal) row.get("service_radius_km"), "bán kính");
        assertSame(SampleOrder.DEPOSIT_PERCENT, (BigDecimal) row.get("deposit_percent"), "% cọc");
        assertSame(SampleOrder.LABOR_INCLUDED_HOURS, (BigDecimal) row.get("labor_included_hours"), "giờ nhân công");
    }

    @Test
    @DisplayName("Xe tải 2 tấn: giá tối thiểu 150.000, ngoài vùng 7.000/km, 3 bậc 30.000 / 20.000 / 15.000")
    void twoTonTruck() {
        var type = jdbc.queryForMap("SELECT id, name, min_fare, out_of_area_price_per_km FROM vehicle_types WHERE capacity_tons = ?",
                SampleOrder.VEHICLE_CAPACITY_TONS);
        assertEquals(SampleOrder.VEHICLE_TYPE_NAME, type.get("name"));
        assertSame(SampleOrder.TWO_TON_MIN_FARE, (BigDecimal) type.get("min_fare"), "giá tối thiểu");
        assertSame(SampleOrder.TWO_TON_OUT_OF_AREA_PER_KM, (BigDecimal) type.get("out_of_area_price_per_km"), "giá ngoài vùng");

        List<BigDecimal> tiers = jdbc.queryForList(
                "SELECT price_per_km FROM vehicle_price_tiers WHERE vehicle_type_id = ? ORDER BY from_km",
                BigDecimal.class, type.get("id"));
        assertEquals(3, tiers.size());
        assertSame(SampleOrder.TWO_TON_TIER_1, tiers.get(0), "bậc 0–10 km");
        assertSame(SampleOrder.TWO_TON_TIER_2, tiers.get(1), "bậc 10–30 km");
        assertSame(SampleOrder.TWO_TON_TIER_3, tiers.get(2), "bậc từ 30 km");
    }

    @Test
    @DisplayName("Dịch vụ: nhân công 160.000, ngoài giờ 80.000, carton vừa 25.000, băng keo 15.000, tháo lắp 150.000; phụ phí lầu, hẻm đã tắt")
    void services() {
        assertSame(SampleOrder.LABOR_PRICE, servicePriceByCode("LABOR"), "LABOR");
        assertSame(SampleOrder.LABOR_OVERTIME_PRICE, servicePriceByCode("LABOR_OVERTIME"), "LABOR_OVERTIME");
        assertEquals(List.of(false, false), jdbc.queryForList(
                "SELECT is_active FROM services WHERE code IN ('SURCHARGE_STAIRS', 'SURCHARGE_DEEP_ALLEY')", Boolean.class));
        assertSame(SampleOrder.CARTON_MEDIUM_PRICE, servicePriceByName(SampleOrder.CARTON_MEDIUM), "carton vừa");
        assertSame(SampleOrder.TAPE_PRICE, servicePriceByName(SampleOrder.TAPE), "băng keo");
        assertSame(SampleOrder.ASSEMBLY_PRICE, servicePriceByName(SampleOrder.ASSEMBLY_WARDROBE_BED), "tháo lắp tủ / giường");
    }
}
