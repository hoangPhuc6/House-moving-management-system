package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges.QuantityChange;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Chạy trên DB thật với V2__seed.sql: báo giá đầu đơn mẫu, rồi bản sửa tại điểm đi và bản quyết toán. Không lưu gì. */
@SpringBootTest
class QuotePricingServiceIntegrationTest {

    @Autowired
    private QuotePricingService quotePricingService;
    @Autowired
    private JdbcTemplate jdbc;

    private Integer serviceId(String name) {
        return jdbc.queryForObject("SELECT id FROM services WHERE name = ?", Integer.class, name);
    }

    private PricingInput sampleOrder() {
        return PricingInput.builder()
                .distanceKm(new BigDecimal("14")).depotToPickupKm(new BigDecimal("6")).depotToDropoffKm(new BigDecimal("24"))
                .vehicles(List.of(new VehicleItem(
                        jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class), 1)))
                .workers(3).estimatedHours(new BigDecimal("5")).floorsFrom(2)
                .materials(List.of(new ServiceItem(serviceId("Thùng carton 60x40x40 (vừa)"), new BigDecimal("10")),
                        new ServiceItem(serviceId("Băng keo đóng gói"), new BigDecimal("2"))))
                .extras(List.of(new ServiceItem(serviceId("Tháo lắp tủ / giường"), new BigDecimal("2"), "Tủ 3 cánh + giường 1m8")))
                .build();
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", được " + actual);
    }

    @Test
    @DisplayName("Đơn mẫu: v1 2.188.000 / cọc 437.600 → bản sửa thêm tủ lạnh 2.308.000 → quyết toán dùng 7 thùng 2.233.000, giữ cọc")
    void sampleOrderVersions() {
        PricingResult v1 = quotePricingService.price(sampleOrder());
        assertEquals(7, v1.lines().size());
        assertNumber("2188000", v1.finalAmount());
        assertNumber("437600", v1.depositRequired());

        PricingResult v2 = quotePricingService.reprice(v1, QuoteChanges.builder()
                .offCatalog(List.of(OffCatalogItem.builder().name("Thêm tủ lạnh 2 cánh").category(QuoteItemCategory.SURCHARGE)
                        .unit("món").quantity(BigDecimal.ONE).unitPrice(new BigDecimal("120000"))
                        .note("Không có trong khảo sát, khiêng 2 lầu").build()))
                .build());
        assertEquals(8, v2.lines().size());
        assertNumber("2308000", v2.finalAmount());
        assertNumber("437600", v2.depositRequired());

        PricingResult settlement = quotePricingService.reprice(v2, QuoteChanges.builder()
                .quantityChanges(List.of(new QuantityChange(4, new BigDecimal("7"))))
                .build());
        assertNumber("175000", settlement.lines().get(4).lineAmount());
        // 2.308.000 − 3 thùng × 25.000
        assertNumber("2233000", settlement.finalAmount());
        assertNumber("437600", settlement.depositRequired());
    }
}
