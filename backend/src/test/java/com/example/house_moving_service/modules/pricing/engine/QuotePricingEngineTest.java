package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuotePricingEngineTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", được " + actual);
    }

    private static PricingInput.PricingInputBuilder v1() {
        return SampleOrder.v1Input().toBuilder();
    }

    @Test
    @DisplayName("Giảm giá: tổng sau giảm = tổng − giảm; cọc tính trên tổng sau giảm")
    void discount() {
        PricingResult r = QuotePricingEngine.price(v1().discountAmount(new BigDecimal("78000")).build(), BOOK);

        assertNumber("2478000", r.amount());
        assertNumber("78000", r.discountAmount());
        assertNumber("2400000", r.finalAmount());
        assertNumber("480000", r.depositRequired());
    }

    @Test
    @DisplayName("Giảm giá bằng đúng tổng → hợp lệ, tổng sau giảm 0, cọc 0")
    void discountEqualsAmount() {
        PricingResult r = QuotePricingEngine.price(v1().discountAmount(new BigDecimal("2478000")).build(), BOOK);
        assertNumber("0", r.finalAmount());
        assertNumber("0", r.depositRequired());
    }

    @Test
    @DisplayName("Giảm giá > tổng → ERR_PRICE_DISCOUNT_INVALID")
    void discountGreaterThanAmount() {
        AppException ex = assertThrows(AppException.class,
                () -> QuotePricingEngine.price(v1().discountAmount(new BigDecimal("2478001")).build(), BOOK));
        assertEquals(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("lớn hơn tổng báo giá 2.478.000"), ex.getMessage());
    }

    @Test
    @DisplayName("Giảm giá âm → ERR_PRICE_DISCOUNT_INVALID")
    void negativeDiscount() {
        assertEquals(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, assertThrows(AppException.class,
                () -> QuotePricingEngine.price(v1().discountAmount(new BigDecimal("-1")).build(), BOOK)).getErrorCode());
    }

    @Test
    @DisplayName("Cọc giữ nguyên: dùng đúng số truyền vào, không tính lại 20%")
    void lockedDeposit() {
        PricingResult r = QuotePricingEngine.price(v1().lockedDeposit(new BigDecimal("400000")).build(), BOOK);
        assertNumber("400000", r.depositRequired());
    }

    @Test
    @DisplayName("Cọc làm tròn theo đồng, HALF_UP: 22.502,5 → 22.503")
    void depositRounding() {
        assertNumber("22503", QuotePricingEngine.deposit(new BigDecimal("112512.5"), null, BOOK.settings()));
        assertNumber("22502", QuotePricingEngine.deposit(new BigDecimal("112512"), null, BOOK.settings()));
    }

    @Test
    @DisplayName("Thành tiền dòng lẻ được làm tròn theo đồng, tổng là số nguyên đồng")
    void lineAmountRounding() {
        // 1,5 cuộn × 15.000,33 = 22.500,495 → 22.500
        PriceBook book = PriceBook.of(BOOK.settings(), List.of(PriceBook.ServicePrice.builder()
                .id(9)
                .name("Băng keo đóng gói")
                .unit("cuộn")
                .price(new BigDecimal("15000.33"))
                .typeCode(com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode.PACKING)
                .active(true)
                .build()), List.of());
        PricingResult r = QuotePricingEngine.price(PricingInput.builder()
                .materials(List.of(new ServiceItem(9, new BigDecimal("1.5")))).build(), book);

        assertNumber("22500", r.lines().get(0).lineAmount());
        assertNumber("22500", r.amount());
        assertEquals(0, r.amount().scale());
    }

    @Test
    @DisplayName("Thứ tự dòng theo nhóm: xe, ngoài vùng, nhân công, lầu / hẻm, vật tư / dịch vụ / ngoài bảng giá")
    void lineOrder() {
        List<QuoteItemCategory> categories = QuotePricingEngine.price(SampleOrder.v2Input(), BOOK).lines().stream()
                .map(PricingResult.Line::category).toList();
        assertEquals(List.of(QuoteItemCategory.VEHICLE, QuoteItemCategory.OUT_OF_AREA, QuoteItemCategory.LABOR,
                QuoteItemCategory.LABOR, QuoteItemCategory.SURCHARGE, QuoteItemCategory.MATERIAL,
                QuoteItemCategory.MATERIAL, QuoteItemCategory.SERVICE, QuoteItemCategory.SURCHARGE), categories);
    }

    @Test
    @DisplayName("Căn cứ báo giá ghi km đã làm tròn lên")
    void basisRoundedKm() {
        PricingResult.Basis b = QuotePricingEngine.price(PricingInput.builder()
                .distanceKm(new BigDecimal("14.3")).depotToPickupKm(new BigDecimal("6")).depotToDropoffKm(new BigDecimal("23.4"))
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1))).build(), BOOK).basis();

        assertNumber("15", b.distanceKm());
        assertNumber("6", b.depotToPickupKm());
        assertNumber("24", b.depotToDropoffKm());
    }

    @Test
    @DisplayName("Đầu vào trống → không có dòng, tổng 0, cọc 0")
    void emptyInput() {
        PricingResult r = QuotePricingEngine.price(PricingInput.builder().build(), BOOK);
        assertTrue(r.lines().isEmpty());
        assertNumber("0", r.amount());
        assertNumber("0", r.depositRequired());
    }
}
