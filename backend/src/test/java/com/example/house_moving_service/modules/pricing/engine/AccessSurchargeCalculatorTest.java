package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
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

/** Phụ phí lầu 100.000 / lầu; phụ phí hẻm 80.000 / đoạn 50 m. */
class AccessSurchargeCalculatorTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

    private static List<Line> lines(int floorsFrom, int floorsTo, int alleyFromM, int alleyToM, PriceBook book) {
        return AccessSurchargeCalculator.lines(PricingInput.builder()
                .floorsFrom(floorsFrom).floorsTo(floorsTo).alleyFromM(alleyFromM).alleyToM(alleyToM)
                .build(), book);
    }

    private static List<Line> lines(int floorsFrom, int floorsTo, int alleyFromM, int alleyToM) {
        return lines(floorsFrom, floorsTo, alleyFromM, alleyToM, BOOK);
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", được " + actual);
    }

    @Test
    @DisplayName("Đơn mẫu: điểm đi 2 lầu → 2 × 100.000 = 200.000, đúng từng cột như đặc tả; không có hẻm")
    void sampleOrder() {
        ExpectedLine expected = SampleOrder.v1Lines().get(4);
        List<Line> lines = AccessSurchargeCalculator.lines(SampleOrder.v1Input(), BOOK);

        assertEquals(1, lines.size());
        Line line = lines.get(0);
        assertEquals(QuoteItemCategory.valueOf(expected.category()), line.category());
        assertNull(line.vehicleTypeId());
        assertEquals(SampleOrder.STAIRS_ID, line.serviceId());
        assertEquals(expected.itemName(), line.itemName());
        assertEquals("lầu", line.unit());
        assertNumber(expected.quantity().toPlainString(), line.quantity());
        assertNumber(expected.unitPrice().toPlainString(), line.unitPrice());
        assertNumber(expected.lineAmount().toPlainString(), line.lineAmount());
        assertFalse(line.isOffCatalog());
        assertEquals(expected.note(), line.note());
    }

    @Test
    @DisplayName("Hẻm 60 m ở điểm đi → 2 đoạn × 80.000 = 160.000")
    void alley60m() {
        List<Line> lines = lines(0, 0, 60, 0);

        assertEquals(1, lines.size());
        Line line = lines.get(0);
        assertEquals(QuoteItemCategory.SURCHARGE, line.category());
        assertEquals(SampleOrder.DEEP_ALLEY_ID, line.serviceId());
        assertEquals("Phụ phí hẻm (trung chuyển)", line.itemName());
        assertEquals("đoạn 50m", line.unit());
        assertNumber("2", line.quantity());
        assertNumber("160000", line.lineAmount());
        assertEquals("Điểm đi hẻm 60 m, tính 2 đoạn 50 m", line.note());
    }

    @ParameterizedTest(name = "{0} m → {1} đoạn")
    @CsvSource({"0, 0", "1, 1", "49, 1", "50, 1", "51, 2", "60, 2", "100, 2", "101, 3", "200, 4"})
    @DisplayName("Số đoạn hẻm làm tròn lên theo 50 m")
    void alleySegments(int meters, int expected) {
        assertEquals(expected, AccessSurchargeCalculator.alleySegments(meters));
    }

    @Test
    @DisplayName("0 lầu, 0 m ở cả hai đầu → không có dòng")
    void nothing() {
        assertTrue(lines(0, 0, 0, 0).isEmpty());
    }

    @Test
    @DisplayName("Cả hai đầu có lầu và hẻm → 4 dòng riêng: lầu đi, lầu đến, hẻm đi, hẻm đến")
    void bothSides() {
        List<Line> lines = lines(2, 3, 60, 120);

        assertEquals(List.of("Điểm đi 2 lầu", "Điểm đến 3 lầu",
                        "Điểm đi hẻm 60 m, tính 2 đoạn 50 m", "Điểm đến hẻm 120 m, tính 3 đoạn 50 m"),
                lines.stream().map(Line::note).toList());
        assertNumber("200000", lines.get(0).lineAmount());
        assertNumber("300000", lines.get(1).lineAmount());
        assertNumber("160000", lines.get(2).lineAmount());
        assertNumber("240000", lines.get(3).lineAmount());
    }

    @Test
    @DisplayName("Bảng giá thiếu dịch vụ lầu / hẻm: chỉ lỗi khi đơn cần dùng tới")
    void missingSystemService() {
        PriceBook noStairs = PriceBook.of(BOOK.settings(),
                BOOK.servicesById().values().stream().filter(s -> !"SURCHARGE_STAIRS".equals(s.code())).toList(),
                BOOK.vehicleTypesById().values());
        assertTrue(lines(0, 0, 0, 0, noStairs).isEmpty());
        assertEquals(ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING,
                assertThrows(AppException.class, () -> lines(2, 0, 0, 0, noStairs)).getErrorCode());

        PriceBook noAlley = PriceBook.of(BOOK.settings(),
                BOOK.servicesById().values().stream().filter(s -> !"SURCHARGE_DEEP_ALLEY".equals(s.code())).toList(),
                BOOK.vehicleTypesById().values());
        assertEquals(1, lines(2, 0, 0, 0, noAlley).size());
        assertEquals(ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING,
                assertThrows(AppException.class, () -> lines(0, 0, 0, 60, noAlley)).getErrorCode());
    }
}
