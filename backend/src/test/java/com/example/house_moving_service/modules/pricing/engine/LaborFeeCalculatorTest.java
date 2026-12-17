package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.engine.SampleOrder.ExpectedLine;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Nhân công 160.000 / người (đã gồm 2 giờ); ngoài giờ 80.000 / người·giờ, làm tròn lên theo block 30 phút. */
class LaborFeeCalculatorTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

    private static List<Line> lines(int workers, String hours, PriceBook book) {
        return LaborFeeCalculator.lines(PricingInput.builder()
                .workers(workers)
                .estimatedHours(hours == null ? null : new BigDecimal(hours))
                .build(), book);
    }

    private static List<Line> lines(int workers, String hours) {
        return lines(workers, hours, BOOK);
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", được " + actual);
    }

    private static void assertSameAsSpec(ExpectedLine expected, Line line) {
        assertEquals(QuoteItemCategory.valueOf(expected.category()), line.category());
        assertNull(line.vehicleTypeId());
        assertEquals(expected.itemName(), line.itemName());
        assertNumber(expected.quantity().toPlainString(), line.quantity());
        assertNumber(expected.unitPrice().toPlainString(), line.unitPrice());
        assertNumber(expected.lineAmount().toPlainString(), line.lineAmount());
        assertFalse(line.isOffCatalog());
        assertEquals(expected.note(), line.note());
    }

    @Test
    @DisplayName("Đơn mẫu 3 người, dự kiến 5h: 2 dòng nhân công và ngoài giờ đúng từng cột như đặc tả")
    void sampleOrder() {
        List<Line> lines = LaborFeeCalculator.lines(SampleOrder.v1Input(), BOOK);

        assertEquals(2, lines.size());
        assertSameAsSpec(SampleOrder.v1Lines().get(2), lines.get(0));
        assertSameAsSpec(SampleOrder.v1Lines().get(3), lines.get(1));
        assertEquals(SampleOrder.LABOR_ID, lines.get(0).serviceId());
        assertEquals("người", lines.get(0).unit());
        assertEquals(SampleOrder.LABOR_OVERTIME_ID, lines.get(1).serviceId());
        assertEquals("người·giờ", lines.get(1).unit());
    }

    @Test
    @DisplayName("5h → ngoài 3h × 3 người = 9 người·giờ = 720.000")
    void fiveHours() {
        Line overtime = lines(3, "5").get(1);
        assertNumber("9", overtime.quantity());
        assertNumber("720000", overtime.lineAmount());
    }

    @Test
    @DisplayName("4h → ngoài 2h × 3 người = 6 người·giờ = 480.000; nhân công 3 × 160.000 = 480.000")
    void fourHours() {
        List<Line> lines = lines(3, "4");
        assertNumber("480000", lines.get(0).lineAmount());
        assertNumber("6", lines.get(1).quantity());
        assertNumber("480000", lines.get(1).lineAmount());
        assertEquals("3 người × 2 giờ (dự kiến 4h)", lines.get(1).note());
    }

    @Test
    @DisplayName("2,2h → ngoài 12 phút, làm tròn lên 0,5h × 3 người = 1,5 người·giờ = 120.000")
    void twoPointTwoHours() {
        Line overtime = lines(3, "2.2").get(1);
        assertNumber("1.5", overtime.quantity());
        assertNumber("120000", overtime.lineAmount());
        assertEquals("3 người × 0,5 giờ (dự kiến 2,2h)", overtime.note());
    }

    @Test
    @DisplayName("2h (đúng số giờ đã gồm) và dưới 2h → chỉ có dòng nhân công, không có dòng ngoài giờ")
    void noOvertime() {
        assertEquals(1, lines(3, "2").size());
        assertEquals(1, lines(3, "1.5").size());
        assertEquals(1, lines(3, null).size(), "chưa có giờ dự kiến thì không tính ngoài giờ");
        assertNumber("480000", lines(3, "2").get(0).lineAmount());
    }

    @ParameterizedTest(name = "{0}h → {1} giờ ngoài")
    @CsvSource({"2.5, 0.5", "2.6, 1", "3.5, 1.5", "4, 2", "2.01, 0.5"})
    @DisplayName("Làm tròn lên theo block 30 phút")
    void blockRounding(String hours, String expected) {
        assertNumber(expected, LaborFeeCalculator.overtimeHours(new BigDecimal(hours), BOOK.settings()));
    }

    @Test
    @DisplayName("Đổi cấu hình: block 20 phút → 2,2h tính 0,33 giờ; nhân công đã gồm 5 giờ → 5h không ngoài giờ")
    void otherSettings() {
        PricingSettingsSnapshot block20 = BOOK.settings().toBuilder().overtimeBlockMinutes(20).build();
        assertNumber("0.33", LaborFeeCalculator.overtimeHours(new BigDecimal("2.2"), block20));

        PricingSettingsSnapshot included5 = BOOK.settings().toBuilder().laborIncludedHours(new BigDecimal("5")).build();
        PriceBook book = PriceBook.of(included5, BOOK.servicesById().values(), BOOK.vehicleTypesById().values());
        List<Line> lines = lines(3, "5", book);
        assertEquals(1, lines.size());
        assertEquals("Đã gồm 5 giờ", lines.get(0).note());
    }

    @Test
    @DisplayName("Không có người đi (0 người): không có dòng nhân công")
    void noWorkers() {
        assertTrue(lines(0, "5").isEmpty());
    }

    @Test
    @DisplayName("Bảng giá thiếu dịch vụ hệ thống LABOR hoặc LABOR_OVERTIME → ERR_PRICE_SYSTEM_SERVICE_MISSING, không bỏ qua như engine cũ")
    void missingSystemService() {
        PriceBook noLabor = PriceBook.of(BOOK.settings(),
                BOOK.servicesById().values().stream().filter(s -> !"LABOR".equals(s.code())).toList(),
                BOOK.vehicleTypesById().values());
        assertEquals(ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING,
                assertThrows(AppException.class, () -> lines(3, "2", noLabor)).getErrorCode());

        PriceBook noOvertime = PriceBook.of(BOOK.settings(),
                BOOK.servicesById().values().stream().filter(s -> !"LABOR_OVERTIME".equals(s.code())).toList(),
                BOOK.vehicleTypesById().values());
        assertEquals(1, lines(3, "2", noOvertime).size(), "không có ngoài giờ thì không cần giá ngoài giờ");
        assertEquals(ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING,
                assertThrows(AppException.class, () -> lines(3, "5", noOvertime)).getErrorCode());
    }
}
