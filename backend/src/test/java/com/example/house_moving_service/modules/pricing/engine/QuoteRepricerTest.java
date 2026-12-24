package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges.QuantityChange;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bảng giá mẫu: nhân công 160.000 / người đã gồm 2 giờ, giờ thêm 80.000 / người·giờ, block 30 phút; xe 2 tấn tối đa 4 người.
 * Đơn mẫu v1 (7 dòng): 0 xe, 1 ngoài vùng, 2 nhân công 3 người, 3 giờ thêm 9 người·giờ (5h), 4 carton 10, 5 băng keo 2, 6 tháo lắp 2.
 */
class QuoteRepricerTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();
    private static final PricingResult V1 = QuotePricingEngine.price(SampleOrder.v1Input(), BOOK);

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", được " + actual);
    }

    private static Line overtime(PricingResult r) {
        return r.lines().stream().filter(l -> SampleOrder.LABOR_OVERTIME_ID == (l.serviceId() == null ? -1 : l.serviceId()))
                .findFirst().orElseThrow();
    }

    private static ServicePrice withPrice(ServicePrice s, String price) {
        return ServicePrice.builder().id(s.id()).code(s.code()).name(s.name()).unit(s.unit())
                .price(new BigDecimal(price)).typeCode(s.typeCode()).active(s.active()).build();
    }

    private static ErrorCode error(PricingResult previous, QuoteChanges changes) {
        return assertThrows(AppException.class, () -> QuoteRepricer.reprice(previous, changes, BOOK)).getErrorCode();
    }

    /** Báo giá đầu của đơn thuê xe 2 tấn, 3 người, thuê theo số giờ (km như đơn mẫu). */
    private static PricingResult truckOnly(String rentalHours) {
        RouteDistances route = RouteDistances.builder()
                .distanceKm(new BigDecimal("14")).depotToPickupKm(new BigDecimal("6")).depotToDropoffKm(new BigDecimal("24"))
                .serviceRadiusKm(new BigDecimal("20")).build();
        return QuotePricingEngine.price(TruckOnlyPricingInputBuilder.build(TruckOnlyOrder.builder()
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1)))
                .workers(3)
                .rentalHours(new BigDecimal(rentalHours))
                .build(), route, BOOK.settings()), BOOK);
    }

    private static BigDecimal quantityOf(PricingResult r, int serviceId) {
        return r.lines().stream().filter(l -> Integer.valueOf(serviceId).equals(l.serviceId()))
                .map(Line::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static PricingResult withUsage(PricingResult previous, int serviceId, String used) {
        return QuoteRepricer.reprice(previous, QuoteChanges.builder()
                .materialUsage(List.of(new ServiceItem(serviceId, new BigDecimal(used)))).build(), BOOK);
    }

    @Test
    @DisplayName("Dùng 8 / 10 thùng → dòng vật tư còn 8, tổng giảm 2 × 25.000; dùng 0 → bỏ dòng")
    void materialUsageReducesLine() {
        PricingResult r = withUsage(V1, SampleOrder.CARTON_MEDIUM_ID, "8");
        assertEquals(0, new BigDecimal("8").compareTo(quantityOf(r, SampleOrder.CARTON_MEDIUM_ID)));
        assertEquals(0, V1.amount().subtract(new BigDecimal("50000")).compareTo(r.amount()));

        assertEquals(V1.lines().size() - 1, withUsage(V1, SampleOrder.CARTON_MEDIUM_ID, "0").lines().size());
    }

    @Test
    @DisplayName("Dùng nhiều hơn báo giá, hoặc vật tư không có trên báo giá → không đổi tiền")
    void materialUsageNeverIncreases() {
        assertEquals(0, V1.amount().compareTo(withUsage(V1, SampleOrder.CARTON_MEDIUM_ID, "12").amount()));
        assertEquals(0, V1.amount().compareTo(withUsage(V1, 999, "0").amount()));
    }

    @Test
    @DisplayName("Vật tư có 2 dòng (gốc 10 + phát sinh 3), dùng 9 → bỏ dòng phát sinh, dòng gốc còn 9")
    void materialUsageAcrossLines() {
        PricingResult v2 = QuoteRepricer.reprice(V1, QuoteChanges.builder()
                .materials(List.of(new ServiceItem(SampleOrder.CARTON_MEDIUM_ID, new BigDecimal("3")))).build(), BOOK);
        PricingResult r = withUsage(v2, SampleOrder.CARTON_MEDIUM_ID, "9");

        assertEquals(V1.lines().size(), r.lines().size());
        assertEquals(0, new BigDecimal("9").compareTo(quantityOf(r, SampleOrder.CARTON_MEDIUM_ID)));
    }

    @Test
    @DisplayName("Số đã dùng âm → ERR_PRICE_INVALID_INPUT")
    void materialUsageNegative() {
        assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, error(V1, QuoteChanges.builder()
                .materialUsage(List.of(new ServiceItem(SampleOrder.CARTON_MEDIUM_ID, new BigDecimal("-1")))).build()));
    }

    @Test
    @DisplayName("Đơn mẫu: v1 + tủ lạnh ngoài bảng giá = v2 (8 dòng, tổng 2.308.000, giữ cọc 437.600)")
    void sampleOrderV2() {
        OffCatalogItem fridge = SampleOrder.v2Input().offCatalog().get(0);
        PricingResult v2 = QuoteRepricer.reprice(V1, QuoteChanges.builder().offCatalog(List.of(fridge)).build(), BOOK);

        assertEquals(8, v2.lines().size());
        assertEquals(V1.lines(), v2.lines().subList(0, 7));
        Line added = v2.lines().get(7);
        assertEquals(SampleOrder.FRIDGE.itemName(), added.itemName());
        assertTrue(added.isOffCatalog());
        assertNumber("2308000", v2.amount());
        assertNumber("2308000", v2.finalAmount());
        assertNumber("437600", v2.depositRequired());
        assertEquals(V1.basis(), v2.basis());
    }

    @Test
    @DisplayName("Không có thay đổi gì → giữ đúng các dòng, tổng, cọc của bản trước")
    void noChanges() {
        PricingResult r = QuoteRepricer.reprice(V1, QuoteChanges.builder().build(), BOOK);
        assertEquals(V1.lines(), r.lines());
        assertNumber("2188000", r.amount());
        assertNumber("437600", r.depositRequired());
    }

    /**
     * Đơn có voucher: bên gọi (quotation) truyền cách tính số giảm theo tổng mới. Ở đây dùng hàm giả để pricing
     * không phụ thuộc module voucher. V1 tổng 2.188.000; thêm tủ lạnh +120.000; bỏ carton −250.000.
     */
    @Nested
    @DisplayName("Số giảm tính lại theo tổng mới (đơn có voucher)")
    class DiscountRecalculated {

        /** 10% tổng, trần {@code max} (null = không trần), tổng dưới {@code minOrder} thì 0. */
        private UnaryOperator<BigDecimal> percent10(String max, String minOrder) {
            return amount -> {
                if (amount.compareTo(new BigDecimal(minOrder)) < 0) {
                    return BigDecimal.ZERO;
                }
                BigDecimal d = amount.multiply(new BigDecimal("0.1")).setScale(0, RoundingMode.HALF_UP);
                return max == null ? d : d.min(new BigDecimal(max));
            };
        }

        private final PricingResult v1Discounted = QuotePricingEngine.price(SampleOrder.v1Input(), BOOK, percent10(null, "0"));
        private final QuoteChanges addFridge =
                QuoteChanges.builder().offCatalog(List.of(SampleOrder.v2Input().offCatalog().get(0))).build();
        private final QuoteChanges dropCarton =
                QuoteChanges.builder().quantityChanges(List.of(new QuantityChange(4, BigDecimal.ZERO))).build();

        @Test
        @DisplayName("Báo giá đầu có voucher 10%: giảm 218.800, cọc 20% trên tổng sau giảm = 393.840")
        void engineUsesDiscountOf() {
            assertNumber("2188000", v1Discounted.amount());
            assertNumber("218800", v1Discounted.discountAmount());
            assertNumber("1969200", v1Discounted.finalAmount());
            assertNumber("393840", v1Discounted.depositRequired());
        }

        @Test
        @DisplayName("10%: tổng tăng 2.188.000 → 2.308.000 thì giảm 218.800 → 230.800; cọc giữ 393.840")
        void percentGrowsWithAmount() {
            PricingResult r = QuoteRepricer.reprice(v1Discounted, addFridge, BOOK, percent10(null, "0"));
            assertNumber("2308000", r.amount());
            assertNumber("230800", r.discountAmount());
            assertNumber("2077200", r.finalAmount());
            assertNumber("393840", r.depositRequired());
        }

        @Test
        @DisplayName("10% trần 225.000: tổng tăng thì giảm dừng ở trần")
        void percentCapped() {
            PricingResult r = QuoteRepricer.reprice(v1Discounted, addFridge, BOOK, percent10("225000", "0"));
            assertNumber("225000", r.discountAmount());
            assertNumber("2083000", r.finalAmount());
        }

        @Test
        @DisplayName("Bỏ carton, tổng 1.938.000 dưới mức tối thiểu 2.000.000 → giảm 0; cọc giữ")
        void belowMinOrder() {
            PricingResult r = QuoteRepricer.reprice(v1Discounted, dropCarton, BOOK, percent10(null, "2000000"));
            assertNumber("1938000", r.amount());
            assertNumber("0", r.discountAmount());
            assertNumber("1938000", r.finalAmount());
            assertNumber("393840", r.depositRequired());
        }

        @Test
        @DisplayName("Giảm cố định 100.000: tổng đổi thì số giảm giữ 100.000")
        void fixedUnchanged() {
            PricingResult r = QuoteRepricer.reprice(v1Discounted, addFridge, BOOK, amount -> new BigDecimal("100000"));
            assertNumber("100000", r.discountAmount());
            assertNumber("2208000", r.finalAmount());
        }

        @Test
        @DisplayName("Không truyền cách tính (đơn không voucher) → giữ số giảm bản trước 218.800")
        void nullKeepsPreviousDiscount() {
            PricingResult r = QuoteRepricer.reprice(v1Discounted, addFridge, BOOK, null);
            assertNumber("218800", r.discountAmount());
            assertNumber("2089200", r.finalAmount());
        }

        @Test
        @DisplayName("Cách tính trả số âm → 3014")
        void negativeDiscount() {
            AppException e = assertThrows(AppException.class, () ->
                    QuoteRepricer.reprice(v1Discounted, addFridge, BOOK, amount -> new BigDecimal("-1")));
            assertEquals(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, e.getErrorCode());
        }
    }

    @Nested
    @DisplayName("Quyết toán đơn thuê xe: thuê 3 giờ, 3 người (giờ thêm cũ 1 giờ × 3 người)")
    class TruckOnlySettlement {

        private final PricingResult rented3h = truckOnly("3");

        @Test
        @DisplayName("Làm 4,5 giờ đúng giờ hệ thống ghi → giờ thêm 2,5 giờ × 3 người = 7,5 người·giờ = 600.000")
        void longer() {
            PricingResult r = QuoteRepricer.reprice(rented3h, QuoteChanges.builder()
                    .hours(new BigDecimal("4.5")).recordedHours(new BigDecimal("4.5")).build(), BOOK);

            Line line = overtime(r);
            assertNumber("7.5", line.quantity());
            assertNumber("80000", line.unitPrice());
            assertNumber("600000", line.lineAmount());
            assertEquals("3 người × 2,5 giờ (tính 4,5h)", line.note());
            assertNumber("4.5", r.basis().estimatedHours());
            assertNumber(rented3h.depositRequired().toPlainString(), r.depositRequired());
        }

        @Test
        @DisplayName("Trưởng nhóm sửa 3,9h hệ thống ghi thành 4,2h có lý do → lố 1,2h làm tròn 1,5h → 2,5 giờ × 3 người; lý do ghi vào note")
        void correctedWithReason() {
            PricingResult r = QuoteRepricer.reprice(rented3h, QuoteChanges.builder()
                    .hours(new BigDecimal("4.2")).recordedHours(new BigDecimal("3.9"))
                    .hoursReason("quên bấm kết thúc").build(), BOOK);

            Line line = overtime(r);
            assertNumber("7.5", line.quantity());
            assertEquals("3 người × 2,5 giờ (tính 4,2h; hệ thống ghi 3,9h; quên bấm kết thúc)", line.note());
        }

        @Test
        @DisplayName("Làm 2 giờ (ít hơn 3 giờ đã thuê) → vẫn tính đủ 3 giờ, các dòng và tổng giữ nguyên")
        void shorter() {
            PricingResult r = QuoteRepricer.reprice(rented3h, QuoteChanges.builder()
                    .hours(new BigDecimal("2")).recordedHours(new BigDecimal("2")).build(), BOOK);

            assertEquals(rented3h.lines(), r.lines());
            assertNumber(rented3h.amount().toPlainString(), r.amount());
            assertNumber("3", r.basis().estimatedHours());
        }

        @Test
        @DisplayName("Sửa giờ khác giờ hệ thống ghi mà không có lý do → 3019")
        void reasonRequired() {
            assertEquals(ErrorCode.ERR_PRICE_HOURS_REASON_REQUIRED, error(rented3h, QuoteChanges.builder()
                    .hours(new BigDecimal("4.2")).recordedHours(new BigDecimal("3.9")).build()));
            assertEquals(ErrorCode.ERR_PRICE_HOURS_REASON_REQUIRED, error(rented3h, QuoteChanges.builder()
                    .hours(new BigDecimal("4.2")).recordedHours(new BigDecimal("3.9")).hoursReason("  ").build()));
        }
    }

    @Test
    @DisplayName("Báo giá 1 giờ, làm 2 giờ: giá nhân công đã gồm 2 giờ đầu nên không có giờ thêm, tổng giữ nguyên; làm 3 giờ → 1 giờ thêm")
    void shortQuote_WithinIncludedHours_NoOvertime() {
        PricingInput oneHour = PricingInput.builder().distanceKm(new BigDecimal("8")).depotToPickupKm(BigDecimal.ONE)
                .depotToDropoffKm(BigDecimal.ONE)
                .vehicles(SampleOrder.v1Input().vehicles()).workers(3).estimatedHours(BigDecimal.ONE).build();
        PricingResult v1 = QuotePricingEngine.price(oneHour, BOOK);

        PricingResult two = QuoteRepricer.reprice(v1, QuoteChanges.builder().hours(new BigDecimal("2"))
                .recordedHours(new BigDecimal("2")).build(), BOOK);
        PricingResult three = QuoteRepricer.reprice(v1, QuoteChanges.builder().hours(new BigDecimal("3"))
                .recordedHours(new BigDecimal("3")).build(), BOOK);

        assertEquals(v1.lines().size(), two.lines().size());
        assertEquals(0, two.amount().compareTo(v1.amount()));
        assertNumber("3", overtime(three).quantity());
    }

    @Test
    @DisplayName("Thuê 2 giờ (chưa có dòng giờ thêm), làm 3 giờ → thêm dòng giờ thêm ngay sau nhân công: 1 giờ × 3 người = 240.000")
    void newOvertimeLine() {
        PricingResult rented2h = truckOnly("2");
        PricingResult r = QuoteRepricer.reprice(rented2h, QuoteChanges.builder()
                .hours(new BigDecimal("3")).recordedHours(new BigDecimal("3")).build(), BOOK);

        assertEquals(rented2h.lines().size() + 1, r.lines().size());
        int laborIndex = r.lines().indexOf(r.lines().stream()
                .filter(l -> l.category() == QuoteItemCategory.LABOR).findFirst().orElseThrow());
        Line line = r.lines().get(laborIndex + 1);
        assertEquals(SampleOrder.LABOR_OVERTIME_ID, line.serviceId());
        assertEquals("Ngoài giờ bốc xếp", line.itemName());
        assertEquals("người·giờ", line.unit());
        assertNumber("3", line.quantity());
        assertNumber("240000", line.lineAmount());
        assertNumber(rented2h.amount().add(new BigDecimal("240000")).toPlainString(), r.amount());
    }

    @Nested
    @DisplayName("Tại điểm đi, khách khai sai (đơn mẫu: 5 giờ, 3 người)")
    class WrongDeclaration {

        @Test
        @DisplayName("Ước lại 6 giờ, thêm 1 người → nhân công 4 × 160.000 = 640.000; giờ thêm (3 + 1) giờ × 4 người = 1.280.000")
        void moreHoursAndWorkers() {
            PricingResult r = QuoteRepricer.reprice(V1, QuoteChanges.builder()
                    .hours(new BigDecimal("6")).workers(4)
                    .hoursReason("Khách khai hẻm 50 m, thực tế 200 m (khảo sát qua ảnh)").build(), BOOK);

            Line labor = r.lines().get(2);
            assertNumber("4", labor.quantity());
            assertNumber("640000", labor.lineAmount());
            assertEquals("Đã gồm 2 giờ", labor.note());
            Line overtime = r.lines().get(3);
            assertNumber("16", overtime.quantity());
            assertNumber("1280000", overtime.lineAmount());
            assertEquals("4 người × 4 giờ (tính 6h; Khách khai hẻm 50 m, thực tế 200 m (khảo sát qua ảnh))", overtime.note());
            // 2.188.000 − 480.000 − 720.000 + 640.000 + 1.280.000
            assertNumber("2908000", r.amount());
            assertNumber("437600", r.depositRequired());
            assertEquals(4, r.basis().workers());
            assertNumber("6", r.basis().estimatedHours());
        }

        @Test
        @DisplayName("Giờ ước lại không lấy từ hệ thống mà thiếu lý do → 3019")
        void reasonRequired() {
            assertEquals(ErrorCode.ERR_PRICE_HOURS_REASON_REQUIRED,
                    error(V1, QuoteChanges.builder().hours(new BigDecimal("6")).build()));
        }

        @Test
        @DisplayName("Thêm người vượt sức chở xe 2 tấn (tối đa 4) → 3016; số người < 1 → 3001")
        void workersLimit() {
            assertEquals(ErrorCode.ERR_PRICE_WORKERS_EXCEED_CAPACITY, error(V1, QuoteChanges.builder().workers(5).build()));
            assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, error(V1, QuoteChanges.builder().workers(0).build()));
        }
    }

    @Nested
    @DisplayName("Quyết toán: số vật tư thực dùng khác")
    class Quantities {

        @Test
        @DisplayName("Carton 10 → 7: dòng còn 7 × 25.000 = 175.000, giữ đơn giá và ghi chú; tổng giảm 75.000")
        void decrease() {
            PricingResult r = QuoteRepricer.reprice(V1, QuoteChanges.builder()
                    .quantityChanges(List.of(new QuantityChange(4, new BigDecimal("7")))).build(), BOOK);

            assertNumber("7", r.lines().get(4).quantity());
            assertNumber("25000", r.lines().get(4).unitPrice());
            assertNumber("175000", r.lines().get(4).lineAmount());
            assertNumber("2113000", r.amount());
        }

        @Test
        @DisplayName("Carton → 0 bỏ dòng, băng keo 2 → 3 cùng lúc: còn 6 dòng")
        void removeAndIncrease() {
            PricingResult r = QuoteRepricer.reprice(V1, QuoteChanges.builder().quantityChanges(List.of(
                    new QuantityChange(4, BigDecimal.ZERO), new QuantityChange(5, new BigDecimal("3")))).build(), BOOK);

            assertEquals(6, r.lines().size());
            assertTrue(r.lines().stream().noneMatch(l -> SampleOrder.CARTON_MEDIUM.equals(l.itemName())));
            assertNumber("45000", r.lines().get(4).lineAmount());
            // 2.188.000 − 250.000 + 15.000
            assertNumber("1953000", r.amount());
        }

        @Test
        @DisplayName("Đổi số lượng dòng xe, nhân công, dòng không có, số âm, đổi 2 lần → 3001")
        void invalid() {
            assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, error(V1, QuoteChanges.builder()
                    .quantityChanges(List.of(new QuantityChange(2, new BigDecimal("4")))).build()));
            assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, error(V1, QuoteChanges.builder()
                    .quantityChanges(List.of(new QuantityChange(0, new BigDecimal("2")))).build()));
            assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, error(V1, QuoteChanges.builder()
                    .quantityChanges(List.of(new QuantityChange(7, BigDecimal.ONE))).build()));
            assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, error(V1, QuoteChanges.builder()
                    .quantityChanges(List.of(new QuantityChange(4, new BigDecimal("-1")))).build()));
            assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, error(V1, QuoteChanges.builder().quantityChanges(List.of(
                    new QuantityChange(4, BigDecimal.ZERO), new QuantityChange(4, BigDecimal.ONE))).build()));
        }
    }

    @Test
    @DisplayName("Cọc của bản trước lớn hơn tổng mới → 3015")
    void depositGreaterThanTotal() {
        PricingResult highDeposit = PricingResult.builder()
                .lines(V1.lines()).amount(V1.amount()).discountAmount(V1.discountAmount())
                .finalAmount(V1.finalAmount()).depositRequired(new BigDecimal("2000000")).basis(V1.basis()).build();

        assertEquals(ErrorCode.ERR_PRICE_DEPOSIT_INVALID, error(highDeposit, QuoteChanges.builder()
                .quantityChanges(List.of(new QuantityChange(4, BigDecimal.ZERO))).build()));
    }

    @Test
    @DisplayName("Bảng giá đổi sau v1 (carton 30.000, giờ thêm 90.000): dòng cũ giữ giá cũ, món thêm lấy giá mới")
    void oldLinesKeepOldPrices() {
        List<ServicePrice> services = BOOK.servicesById().values().stream().map(s -> switch (s.id()) {
            case SampleOrder.CARTON_MEDIUM_ID -> withPrice(s, "30000");
            case SampleOrder.LABOR_OVERTIME_ID -> withPrice(s, "90000");
            default -> s;
        }).toList();
        PriceBook newBook = PriceBook.of(BOOK.settings(), services, BOOK.vehicleTypesById().values());

        PricingResult r = QuoteRepricer.reprice(V1, QuoteChanges.builder()
                .hours(new BigDecimal("6")).hoursReason("Khách khai sai")
                .materials(List.of(new ServiceItem(SampleOrder.CARTON_MEDIUM_ID, new BigDecimal("2")))).build(), newBook);

        assertNumber("25000", r.lines().get(4).unitPrice());
        assertNumber("80000", r.lines().get(3).unitPrice());
        Line added = r.lines().get(r.lines().size() - 1);
        assertEquals(SampleOrder.CARTON_MEDIUM, added.itemName());
        assertNumber("30000", added.unitPrice());
        assertNumber("60000", added.lineAmount());
    }
}
