package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.engine.QuotePricingEngine;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chạy trên DB thật với V2__seed.sql: nạp bảng giá rồi tính đơn mẫu bằng engine mới, phải ra đúng đặc tả.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Transactional
class PriceBookLoaderIntegrationTest {

    @Autowired
    private PriceBookLoader priceBookLoader;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private static Integer serviceId(PriceBook book, String name) {
        return book.servicesById().values().stream().filter(s -> name.equals(s.name()))
                .findFirst().orElseThrow(() -> new AssertionError("không có dịch vụ " + name)).id();
    }

    private static Integer vehicleTypeId(PriceBook book, String name) {
        return book.vehicleTypesById().values().stream().filter(v -> name.equals(v.name()))
                .findFirst().orElseThrow(() -> new AssertionError("không có loại xe " + name)).id();
    }

    /** Đơn mẫu BK-2026-0001, dùng id thật trong DB. */
    private static PricingInput.PricingInputBuilder sampleOrder(PriceBook book) {
        return PricingInput.builder()
                .distanceKm(new BigDecimal("14")).depotToPickupKm(new BigDecimal("6")).depotToDropoffKm(new BigDecimal("24"))
                .vehicles(List.of(new VehicleItem(vehicleTypeId(book, "Xe tải 2 tấn"), 1)))
                .workers(3).estimatedHours(new BigDecimal("5"))
                .floorsFrom(2).floorsTo(0)
                .materials(List.of(
                        new ServiceItem(serviceId(book, "Thùng carton 60x40x40 (vừa)"), new BigDecimal("10")),
                        new ServiceItem(serviceId(book, "Băng keo đóng gói"), new BigDecimal("2"))))
                .extras(List.of(new ServiceItem(serviceId(book, "Tháo lắp tủ / giường"), new BigDecimal("2"),
                        "Tủ 3 cánh + giường 1m8")));
    }

    @Test
    @DisplayName("Nạp từ seed: cấu hình giá, 12 dịch vụ (5 dịch vụ hệ thống), 3 loại xe mỗi loại 3 bậc theo thứ tự")
    void loadsSeed() {
        PriceBook book = priceBookLoader.load();

        assertEquals(0, new BigDecimal("20").compareTo(book.settings().serviceRadiusKm()));
        assertEquals(12, book.servicesById().size());
        for (SystemServiceCode code : SystemServiceCode.values()) {
            assertTrue(book.service(code).isPresent(), "thiếu dịch vụ hệ thống " + code);
        }
        assertEquals(3, book.vehicleTypesById().size());
        book.vehicleTypesById().values().forEach(v -> {
            assertEquals(3, v.tiers().size(), v.name());
            assertEquals(0, BigDecimal.ZERO.compareTo(v.tiers().get(0).fromKm()), v.name());
            assertEquals(null, v.tiers().get(2).toKm(), v.name());
        });
        // Phụ phí lầu, hẻm vẫn nạp nhưng đã tắt; các dịch vụ khác đều đang hoạt động
        assertFalse(book.service(SystemServiceCode.SURCHARGE_STAIRS).orElseThrow().active());
        assertFalse(book.service(SystemServiceCode.SURCHARGE_DEEP_ALLEY).orElseThrow().active());
        assertTrue(book.servicesById().values().stream()
                .filter(s -> s.code() == null || !s.code().startsWith("SURCHARGE_"))
                .allMatch(PriceBook.ServicePrice::active));
    }

    @Test
    @DisplayName("Đơn mẫu v1 tính từ bảng giá trong DB: 7 dòng, tổng 2.188.000, cọc 437.600")
    void sampleOrderV1() {
        PriceBook book = priceBookLoader.load();
        PricingResult r = QuotePricingEngine.price(sampleOrder(book).build(), book);

        assertEquals(7, r.lines().size());
        assertEquals(0, new BigDecimal("2188000").compareTo(r.finalAmount()));
        assertEquals(0, new BigDecimal("437600").compareTo(r.depositRequired()));
    }

    @Test
    @DisplayName("Đơn mẫu v2 tính từ bảng giá trong DB: thêm tủ lạnh 120.000, giữ cọc → tổng 2.308.000, cọc 437.600")
    void sampleOrderV2() {
        PriceBook book = priceBookLoader.load();
        PricingResult r = QuotePricingEngine.price(sampleOrder(book)
                .offCatalog(List.of(OffCatalogItem.builder().name("Thêm tủ lạnh 2 cánh").category(QuoteItemCategory.SURCHARGE)
                        .unit("món").quantity(BigDecimal.ONE).unitPrice(new BigDecimal("120000"))
                        .note("Không có trong khảo sát, khiêng 2 lầu").build()))
                .lockedDeposit(new BigDecimal("437600")).build(), book);

        assertEquals(8, r.lines().size());
        assertEquals(0, new BigDecimal("2308000").compareTo(r.finalAmount()));
        assertEquals(0, new BigDecimal("437600").compareTo(r.depositRequired()));
    }

    @Test
    @DisplayName("Phí chờ tính từ bảng giá trong DB: chờ 50 phút → 50.000")
    void waitFee() {
        assertEquals(0, new BigDecimal("50000").compareTo(QuotePricingEngine.waitFee(50, priceBookLoader.load())));
    }

    @Test
    @DisplayName("Tắt loại dịch vụ PACKING trong DB → các thùng carton có trong bảng giá nhưng không dùng được")
    void inactiveServiceType() {
        jdbc.update("UPDATE service_types SET is_active = false WHERE code = 'PACKING'");
        entityManager.clear();

        PriceBook book = priceBookLoader.load();
        assertFalse(book.service(serviceId(book, "Thùng carton 60x40x40 (vừa)")).orElseThrow().active());
        assertTrue(book.service(SystemServiceCode.LABOR).orElseThrow().active());
    }

    @Test
    @DisplayName("Nạp bảng giá bằng đúng 4 câu truy vấn (cấu hình, dịch vụ kèm loại, loại xe, bậc giá)")
    void queryCount() {
        entityManager.clear();
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        PriceBook book = priceBookLoader.load();
        // Đọc tới loại dịch vụ của mọi dịch vụ, không được phát sinh thêm truy vấn
        book.servicesById().values().forEach(PriceBook.ServicePrice::typeCode);

        assertEquals(4, stats.getPrepareStatementCount(), "số câu truy vấn");
    }
}
