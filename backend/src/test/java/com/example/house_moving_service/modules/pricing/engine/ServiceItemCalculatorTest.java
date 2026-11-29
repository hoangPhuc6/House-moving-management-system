package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.pricing.engine.SampleOrder.ExpectedLine;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceItemCalculatorTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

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
        assertEquals(expected.isOffCatalog(), line.isOffCatalog());
        assertEquals(expected.note(), line.note());
    }

    private static OffCatalogItem.OffCatalogItemBuilder fridge() {
        return OffCatalogItem.builder().name("Thêm tủ lạnh 2 cánh").category(QuoteItemCategory.SURCHARGE)
                .unit("món").quantity(BigDecimal.ONE).unitPrice(new BigDecimal("120000"))
                .note("Không có trong khảo sát, khiêng 2 lầu");
    }

    private static List<Line> offCatalog(OffCatalogItem item) {
        return ServiceItemCalculator.lines(PricingInput.builder().offCatalog(List.of(item)).build(), BOOK);
    }

    private static void assertRejected(OffCatalogItem item, String reason) {
        AppException ex = assertThrows(AppException.class, () -> offCatalog(item));
        assertEquals(ErrorCode.ERR_PRICE_OFF_CATALOG_INVALID, ex.getErrorCode());
        assertTrue(ex.getMessage().contains(reason), () -> "câu lỗi \"" + ex.getMessage() + "\" không có \"" + reason + "\"");
    }

    @Test
    @DisplayName("Đơn mẫu v1: carton 10 × 25.000, băng keo 2 × 15.000, tháo lắp 2 × 150.000, đúng từng cột như đặc tả")
    void sampleOrderV1() {
        List<Line> lines = ServiceItemCalculator.lines(SampleOrder.v1Input(), BOOK);

        assertEquals(3, lines.size());
        assertSameAsSpec(SampleOrder.v1Lines().get(5), lines.get(0));
        assertSameAsSpec(SampleOrder.v1Lines().get(6), lines.get(1));
        assertSameAsSpec(SampleOrder.v1Lines().get(7), lines.get(2));
        assertEquals(SampleOrder.CARTON_MEDIUM_ID, lines.get(0).serviceId());
        assertEquals("thùng", lines.get(0).unit());
        assertEquals(SampleOrder.ASSEMBLY_ID, lines.get(2).serviceId());
    }

    @Test
    @DisplayName("Carton 10 × 25.000 = 250.000 (MATERIAL); tháo lắp 2 × 150.000 = 300.000 (SERVICE)")
    void cartonAndAssembly() {
        List<Line> lines = ServiceItemCalculator.lines(PricingInput.builder()
                .materials(List.of(new ServiceItem(SampleOrder.CARTON_MEDIUM_ID, new BigDecimal("10"))))
                .extras(List.of(new ServiceItem(SampleOrder.ASSEMBLY_ID, new BigDecimal("2"))))
                .build(), BOOK);

        assertEquals(QuoteItemCategory.MATERIAL, lines.get(0).category());
        assertNumber("250000", lines.get(0).lineAmount());
        assertEquals(QuoteItemCategory.SERVICE, lines.get(1).category());
        assertNumber("300000", lines.get(1).lineAmount());
        assertNull(lines.get(1).note(), "không nhập ghi chú thì để trống");
    }

    @Test
    @DisplayName("Đơn mẫu v2: dòng tủ lạnh ngoài bảng giá 1 × 120.000, isOffCatalog = true, đúng như đặc tả")
    void sampleOrderV2Fridge() {
        List<Line> lines = ServiceItemCalculator.lines(SampleOrder.v2Input(), BOOK);

        assertEquals(4, lines.size());
        Line fridge = lines.get(3);
        assertSameAsSpec(SampleOrder.FRIDGE, fridge);
        assertTrue(fridge.isOffCatalog());
        assertNull(fridge.serviceId());
        assertEquals("món", fridge.unit());
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ServiceTypeCode.class)
    @DisplayName("Loại dòng theo loại dịch vụ: PACKING → MATERIAL, ASSEMBLY → SERVICE, SURCHARGE → SURCHARGE, LABOR → LABOR")
    void categoryMapping(ServiceTypeCode typeCode) {
        QuoteItemCategory expected = switch (typeCode) {
            case PACKING -> QuoteItemCategory.MATERIAL;
            case ASSEMBLY -> QuoteItemCategory.SERVICE;
            case SURCHARGE -> QuoteItemCategory.SURCHARGE;
            case LABOR -> QuoteItemCategory.LABOR;
        };
        assertEquals(expected, ServiceItemCalculator.categoryOf(typeCode));
    }

    @Test
    @DisplayName("Loại dòng theo loại dịch vụ, không theo danh sách: dịch vụ SURCHARGE đặt trong extras vẫn là SURCHARGE")
    void categoryFollowsServiceType() {
        Line line = ServiceItemCalculator.lines(PricingInput.builder()
                .extras(List.of(new ServiceItem(SampleOrder.STAIRS_ID, BigDecimal.ONE, "Khiêng thêm 1 lầu"))).build(), BOOK).get(0);

        assertEquals(QuoteItemCategory.SURCHARGE, line.category());
        assertFalse(line.isOffCatalog());
        assertEquals("Khiêng thêm 1 lầu", line.note());
    }

    @Test
    @DisplayName("Số lượng thập phân được: 1,5 cuộn băng keo × 15.000 = 22.500")
    void decimalQuantity() {
        Line line = ServiceItemCalculator.lines(PricingInput.builder()
                .materials(List.of(new ServiceItem(SampleOrder.TAPE_ID, new BigDecimal("1.5")))).build(), BOOK).get(0);
        assertNumber("22500", line.lineAmount());
    }

    @ParameterizedTest(name = "note = \"{0}\"")
    @ValueSource(strings = {"", "   "})
    @DisplayName("Khoản ngoài bảng giá thiếu note (rỗng) → lỗi")
    void offCatalog_blankNote(String note) {
        assertRejected(fridge().note(note).build(), "phải có ghi chú giải thích");
    }

    @Test
    @DisplayName("Khoản ngoài bảng giá thiếu note (null) → lỗi")
    void offCatalog_nullNote() {
        assertRejected(fridge().note(null).build(), "phải có ghi chú giải thích");
    }

    @Test
    @DisplayName("Khoản ngoài bảng giá thiếu tên, thiếu loại dòng, hoặc chọn loại VEHICLE / OUT_OF_AREA → lỗi")
    void offCatalog_otherRules() {
        assertRejected(fridge().name("  ").build(), "phải có tên");
        assertRejected(fridge().category(null).build(), "phải chọn loại dòng");
        assertRejected(fridge().category(QuoteItemCategory.VEHICLE).build(), "không được thuộc loại VEHICLE");
        assertRejected(fridge().category(QuoteItemCategory.OUT_OF_AREA).build(), "không được thuộc loại OUT_OF_AREA");
    }

    @Test
    @DisplayName("Dịch vụ không có trong bảng giá → ERR_PRICE_SERVICE_UNKNOWN")
    void unknownService() {
        PricingInput input = PricingInput.builder()
                .materials(List.of(new ServiceItem(999, BigDecimal.ONE))).build();
        assertEquals(ErrorCode.ERR_PRICE_SERVICE_UNKNOWN,
                assertThrows(AppException.class, () -> ServiceItemCalculator.lines(input, BOOK)).getErrorCode());
    }

    @Test
    @DisplayName("Không có vật tư, dịch vụ thêm, khoản ngoài bảng giá → không có dòng")
    void nothing() {
        assertTrue(ServiceItemCalculator.lines(PricingInput.builder().build(), BOOK).isEmpty());
    }
}
