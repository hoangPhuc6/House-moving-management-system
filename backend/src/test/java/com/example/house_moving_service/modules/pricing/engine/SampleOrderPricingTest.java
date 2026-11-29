package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.modules.pricing.engine.SampleOrder.ExpectedLine;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Engine tính đơn mẫu BK-2026-0001 phải ra đúng từng dòng, tổng và cọc như đặc tả ({@link SampleOrder}).
 */
class SampleOrderPricingTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

    private static void assertNumber(BigDecimal expected, BigDecimal actual, String what) {
        assertEquals(0, expected.compareTo(actual), what + ": mong đợi " + expected + ", được " + actual);
    }

    /** So từng dòng: loại dòng, mã dịch vụ hệ thống, tên, số lượng, đơn giá, thành tiền, ngoài bảng giá, note. */
    private static void assertLines(List<ExpectedLine> expected, List<Line> actual) {
        assertEquals(expected.size(), actual.size(), "số dòng");
        for (int i = 0; i < expected.size(); i++) {
            ExpectedLine e = expected.get(i);
            Line a = actual.get(i);
            String where = "dòng " + (i + 1) + " (" + e.itemName() + ")";
            assertEquals(e.category(), a.category().name(), where + ": loại dòng");
            String code = a.serviceId() == null ? null : BOOK.service(a.serviceId()).orElseThrow().code();
            assertEquals(e.serviceCode(), code, where + ": mã dịch vụ hệ thống");
            assertEquals(e.itemName(), a.itemName(), where + ": tên");
            assertNumber(e.quantity(), a.quantity(), where + ": số lượng");
            assertNumber(e.unitPrice(), a.unitPrice(), where + ": đơn giá");
            assertNumber(e.lineAmount(), a.lineAmount(), where + ": thành tiền");
            assertEquals(e.isOffCatalog(), a.isOffCatalog(), where + ": ngoài bảng giá");
            assertEquals(e.note(), a.note(), where + ": note");
        }
    }

    @Test
    @DisplayName("v1: đúng 7 dòng như đặc tả, tổng 2.188.000, cọc 437.600")
    void v1() {
        PricingResult result = QuotePricingEngine.price(SampleOrder.v1Input(), BOOK);

        assertLines(SampleOrder.v1Lines(), result.lines());
        assertNumber(SampleOrder.V1_AMOUNT, result.amount(), "tổng");
        assertNumber(BigDecimal.ZERO, result.discountAmount(), "giảm giá");
        assertNumber(SampleOrder.V1_AMOUNT, result.finalAmount(), "tổng sau giảm");
        assertNumber(SampleOrder.V1_DEPOSIT, result.depositRequired(), "cọc");
    }

    @Test
    @DisplayName("v2: thêm dòng ngoài bảng giá \"Thêm tủ lạnh 2 cánh\" 120.000 và giữ cọc cũ → tổng 2.308.000, cọc 437.600")
    void v2() {
        PricingResult result = QuotePricingEngine.price(SampleOrder.v2Input(), BOOK);

        assertLines(SampleOrder.v2Lines(), result.lines());
        assertNumber(SampleOrder.V2_AMOUNT, result.amount(), "tổng");
        assertNumber(SampleOrder.V2_AMOUNT, result.finalAmount(), "tổng sau giảm");
        assertNumber(SampleOrder.V2_DEPOSIT, result.depositRequired(), "cọc");
    }

    @Test
    @DisplayName("Căn cứ báo giá của đơn mẫu khớp đặc tả: 14 km, 6 / 24 km, bán kính 20, 3 người, 5 giờ, 2 / 0 lầu, 0 / 0 m")
    void basis() {
        PricingResult.Basis b = QuotePricingEngine.price(SampleOrder.v1Input(), BOOK).basis();

        assertNumber(new BigDecimal("14"), b.distanceKm(), "km");
        assertNumber(new BigDecimal("6"), b.depotToPickupKm(), "bãi → điểm đi");
        assertNumber(new BigDecimal("24"), b.depotToDropoffKm(), "bãi → điểm đến");
        assertNumber(new BigDecimal("20"), b.serviceRadiusKm(), "bán kính");
        assertEquals(3, b.workers());
        assertNumber(new BigDecimal("5"), b.estimatedHours(), "giờ dự kiến");
        assertEquals(2, b.floorsFrom());
        assertEquals(0, b.floorsTo());
        assertEquals(0, b.alleyFromM());
        assertEquals(0, b.alleyToM());
    }
}
