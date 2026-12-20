package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mỗi lỗi 1 test, gọi qua engine để chắc kiểm tra chạy trước khi tính. Đầu vào gốc là đơn mẫu v1 (hợp lệ). */
class PricingInputValidatorTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

    private static PricingInput.PricingInputBuilder v1() {
        return SampleOrder.v1Input().toBuilder();
    }

    private static AppException reject(PricingInput input, PriceBook book, ErrorCode expected) {
        AppException ex = assertThrows(AppException.class, () -> QuotePricingEngine.price(input, book));
        assertEquals(expected, ex.getErrorCode(), ex.getMessage());
        return ex;
    }

    private static AppException reject(PricingInput input, ErrorCode expected) {
        return reject(input, BOOK, expected);
    }

    private static void assertMessage(AppException ex, String part) {
        assertTrue(ex.getMessage().contains(part), () -> "câu lỗi \"" + ex.getMessage() + "\" không có \"" + part + "\"");
    }

    /** Bảng giá mẫu với 1 dịch vụ được thay đổi (tắt, đổi loại...). */
    private static PriceBook bookWithService(int id, UnaryOperator<ServicePrice> change) {
        List<ServicePrice> services = new ArrayList<>();
        BOOK.servicesById().values().forEach(s -> services.add(s.id() == id ? change.apply(s) : s));
        return PriceBook.of(BOOK.settings(), services, BOOK.vehicleTypesById().values());
    }

    private static PriceBook bookWithTwoTon(boolean active, List<PriceBook.Tier> tiers, Integer maxWorkers) {
        VehiclePrice t = BOOK.vehicleType(SampleOrder.TWO_TON_ID).orElseThrow();
        VehiclePrice changed = VehiclePrice.builder()
                .id(t.id())
                .name(t.name())
                .minFare(t.minFare())
                .outOfAreaPricePerKm(t.outOfAreaPricePerKm())
                .maxWorkers(maxWorkers)
                .active(active)
                .tiers(tiers)
                .build();
        return PriceBook.of(BOOK.settings(), BOOK.servicesById().values(), List.of(changed));
    }

    private static ServicePrice inactive(ServicePrice s) {
        return ServicePrice.builder()
                .id(s.id())
                .code(s.code())
                .name(s.name())
                .unit(s.unit())
                .price(s.price())
                .typeCode(s.typeCode())
                .active(false)
                .build();
    }

    @Test
    @DisplayName("Đơn mẫu v1, v2 hợp lệ: không báo lỗi")
    void sampleOrderValid() {
        assertDoesNotThrow(() -> QuotePricingEngine.price(SampleOrder.v1Input(), BOOK));
        assertDoesNotThrow(() -> QuotePricingEngine.price(SampleOrder.v2Input(), BOOK));
    }

    // ---------- Loại xe ----------

    @Test
    @DisplayName("Loại xe không có trong bảng giá → ERR_PRICE_VEHICLE_TYPE_UNKNOWN")
    void vehicleTypeUnknown() {
        reject(v1().vehicles(List.of(new VehicleItem(99, 1))).build(), ErrorCode.ERR_PRICE_VEHICLE_TYPE_UNKNOWN);
    }

    @Test
    @DisplayName("Loại xe đã tắt → ERR_PRICE_VEHICLE_TYPE_INACTIVE")
    void vehicleTypeInactive() {
        PriceBook book = bookWithTwoTon(false, BOOK.vehicleType(SampleOrder.TWO_TON_ID).orElseThrow().tiers(), 4);
        assertMessage(reject(SampleOrder.v1Input(), book, ErrorCode.ERR_PRICE_VEHICLE_TYPE_INACTIVE), "Xe tải 2 tấn");
    }

    @Test
    @DisplayName("Loại xe chưa có bậc giá → ERR_PRICE_VEHICLE_TYPE_NO_TIERS")
    void vehicleTypeNoTiers() {
        reject(SampleOrder.v1Input(), bookWithTwoTon(true, List.of(), 4), ErrorCode.ERR_PRICE_VEHICLE_TYPE_NO_TIERS);
    }

    @Test
    @DisplayName("Số xe ≤ 0 → ERR_PRICE_INVALID_INPUT")
    void vehicleQuantityNotPositive() {
        reject(v1().vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 0))).build(), ErrorCode.ERR_PRICE_INVALID_INPUT);
    }

    // ---------- Km ----------

    @Test
    @DisplayName("Km âm → ERR_PRICE_INVALID_INPUT")
    void negativeKm() {
        assertMessage(reject(v1().distanceKm(new BigDecimal("-1")).build(), ErrorCode.ERR_PRICE_INVALID_INPUT),
                "km điểm đi → điểm đến không được âm");
        reject(v1().depotToDropoffKm(new BigDecimal("-0.5")).build(), ErrorCode.ERR_PRICE_INVALID_INPUT);
    }

    @Test
    @DisplayName("Có xe mà thiếu km điểm đi → điểm đến → ERR_PRICE_INVALID_INPUT")
    void missingDistanceWithVehicles() {
        assertMessage(reject(v1().distanceKm(null).build(), ErrorCode.ERR_PRICE_INVALID_INPUT), "thiếu km điểm đi → điểm đến");
    }

    @Test
    @DisplayName("Có xe mà thiếu km từ bãi → ERR_PRICE_INVALID_INPUT (không coi như không vượt, tránh mất phí ngoài vùng)")
    void missingDepotKmWithVehicles() {
        assertMessage(reject(v1().depotToPickupKm(null).build(), ErrorCode.ERR_PRICE_INVALID_INPUT), "thiếu km bãi xe → điểm đi");
        assertMessage(reject(v1().depotToDropoffKm(null).build(), ErrorCode.ERR_PRICE_INVALID_INPUT), "thiếu km bãi xe → điểm đến");
    }

    @Test
    @DisplayName("Không có xe thì không bắt buộc km (báo giá chỉ có vật tư)")
    void noVehiclesNoKmNeeded() {
        assertDoesNotThrow(() -> QuotePricingEngine.price(PricingInput.builder()
                .materials(List.of(new ServiceItem(SampleOrder.CARTON_MEDIUM_ID, BigDecimal.TEN))).build(), BOOK));
    }

    // ---------- Người, giờ, lầu, hẻm ----------

    @Test
    @DisplayName("Số người vượt sức chở: 5 người, 1 xe 2 tấn (tối đa 4) → ERR_PRICE_WORKERS_EXCEED_CAPACITY")
    void workersExceedCapacity() {
        AppException ex = reject(v1().workers(5).build(), ErrorCode.ERR_PRICE_WORKERS_EXCEED_CAPACITY);
        assertMessage(ex, "Số người (5)");
        assertMessage(ex, "tối đa 4 người");
    }

    @Test
    @DisplayName("Sức chở cộng theo số xe: 6 người với 2 xe 2 tấn (tối đa 8) → hợp lệ; đúng bằng sức chở → hợp lệ")
    void capacityAddsUp() {
        assertDoesNotThrow(() -> QuotePricingEngine.price(v1().workers(6)
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 2))).build(), BOOK));
        assertDoesNotThrow(() -> QuotePricingEngine.price(v1().workers(4).build(), BOOK));
    }

    @Test
    @DisplayName("Loại xe không có số người tối đa: không giới hạn số người, nhưng vẫn kiểm tra dịch vụ hệ thống")
    void noMaxWorkersStillChecksSystemServices() {
        PriceBook noLimit = bookWithTwoTon(true, BOOK.vehicleType(SampleOrder.TWO_TON_ID).orElseThrow().tiers(), null);
        assertDoesNotThrow(() -> QuotePricingEngine.price(v1().workers(10).build(), noLimit));

        PriceBook noLimitNoLabor = PriceBook.of(BOOK.settings(),
                BOOK.servicesById().values().stream().filter(s -> !"LABOR".equals(s.code())).toList(),
                noLimit.vehicleTypesById().values());
        reject(SampleOrder.v1Input(), noLimitNoLabor, ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING);
    }

    @Test
    @DisplayName("Đơn chỉ thuê xe: 1 tài xế, 1 xe, không vật tư → hợp lệ")
    void truckOnlyWithDriver() {
        assertDoesNotThrow(() -> QuotePricingEngine.price(PricingInput.builder()
                .distanceKm(new BigDecimal("8")).depotToPickupKm(new BigDecimal("5")).depotToDropoffKm(new BigDecimal("9"))
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1)))
                .workers(1).estimatedHours(new BigDecimal("4")).build(), BOOK));
    }

    @Test
    @DisplayName("Số người âm, giờ dự kiến ≤ 0, số lầu âm, số mét hẻm âm → ERR_PRICE_INVALID_INPUT")
    void negativeCounts() {
        reject(v1().workers(-1).build(), ErrorCode.ERR_PRICE_INVALID_INPUT);
        reject(v1().estimatedHours(BigDecimal.ZERO).build(), ErrorCode.ERR_PRICE_INVALID_INPUT);
        reject(v1().floorsTo(-1).build(), ErrorCode.ERR_PRICE_INVALID_INPUT);
        reject(v1().alleyFromM(-10).build(), ErrorCode.ERR_PRICE_INVALID_INPUT);
    }

    // ---------- Dịch vụ ----------

    @Test
    @DisplayName("Thiếu dịch vụ hệ thống đơn cần dùng → ERR_PRICE_SYSTEM_SERVICE_MISSING")
    void systemServiceMissing() {
        PriceBook noLabor = PriceBook.of(BOOK.settings(),
                BOOK.servicesById().values().stream().filter(s -> !"LABOR".equals(s.code())).toList(),
                BOOK.vehicleTypesById().values());
        assertMessage(reject(SampleOrder.v1Input(), noLabor, ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING), "LABOR");
    }

    @Test
    @DisplayName("Có lầu, hẻm mà phụ phí lầu, hẻm đã tắt hoặc không có trong bảng giá → vẫn tính được, không báo lỗi")
    void floorsAndAlleyNeedNoSurchargeService() {
        PriceBook noSurcharge = PriceBook.of(BOOK.settings(),
                BOOK.servicesById().values().stream()
                        .filter(s -> s.code() == null || !s.code().startsWith("SURCHARGE_")).toList(),
                BOOK.vehicleTypesById().values());
        var input = v1().floorsTo(3).alleyFromM(80).build();
        assertDoesNotThrow(() -> QuotePricingEngine.price(input, BOOK));
        assertDoesNotThrow(() -> QuotePricingEngine.price(input, noSurcharge));
    }

    @Test
    @DisplayName("Dịch vụ hệ thống đã tắt → ERR_PRICE_SERVICE_INACTIVE")
    void systemServiceInactive() {
        reject(SampleOrder.v1Input(), bookWithService(SampleOrder.LABOR_ID, PricingInputValidatorTest::inactive),
                ErrorCode.ERR_PRICE_SERVICE_INACTIVE);
    }

    @Test
    @DisplayName("Dịch vụ không có trong bảng giá → ERR_PRICE_SERVICE_UNKNOWN")
    void serviceUnknown() {
        reject(v1().extras(List.of(new ServiceItem(999, BigDecimal.ONE))).build(), ErrorCode.ERR_PRICE_SERVICE_UNKNOWN);
    }

    @Test
    @DisplayName("Vật tư / dịch vụ thêm đã tắt → ERR_PRICE_SERVICE_INACTIVE")
    void catalogServiceInactive() {
        assertMessage(reject(SampleOrder.v1Input(), bookWithService(SampleOrder.TAPE_ID, PricingInputValidatorTest::inactive),
                ErrorCode.ERR_PRICE_SERVICE_INACTIVE), "Băng keo đóng gói");
        reject(SampleOrder.v1Input(), bookWithService(SampleOrder.ASSEMBLY_ID, PricingInputValidatorTest::inactive),
                ErrorCode.ERR_PRICE_SERVICE_INACTIVE);
    }

    @Test
    @DisplayName("Số lượng vật tư / dịch vụ thêm ≤ 0 → ERR_PRICE_INVALID_INPUT")
    void serviceQuantityNotPositive() {
        reject(v1().materials(List.of(new ServiceItem(SampleOrder.TAPE_ID, BigDecimal.ZERO))).build(), ErrorCode.ERR_PRICE_INVALID_INPUT);
        reject(v1().extras(List.of(new ServiceItem(SampleOrder.ASSEMBLY_ID, new BigDecimal("-1")))).build(), ErrorCode.ERR_PRICE_INVALID_INPUT);
    }

    @Test
    @DisplayName("Đưa dịch vụ không phải PACKING vào vật tư → ERR_PRICE_MATERIAL_NOT_PACKING")
    void materialNotPacking() {
        AppException ex = reject(v1().materials(List.of(new ServiceItem(SampleOrder.ASSEMBLY_ID, BigDecimal.ONE))).build(),
                ErrorCode.ERR_PRICE_MATERIAL_NOT_PACKING);
        assertMessage(ex, "Tháo lắp tủ / giường");
        // Dịch vụ thêm thì nhận mọi loại
        assertDoesNotThrow(() -> QuotePricingEngine.price(v1().extras(List.of(
                new ServiceItem(SampleOrder.CARTON_MEDIUM_ID, BigDecimal.ONE))).build(), BOOK));
        assertEquals(ServiceTypeCode.ASSEMBLY, BOOK.service(SampleOrder.ASSEMBLY_ID).orElseThrow().typeCode());
    }

    @Test
    @DisplayName("Thêm tay dịch vụ hệ thống (nhân công, ngoài giờ, phí chờ) → ERR_PRICE_SYSTEM_SERVICE_NOT_ALLOWED")
    void systemServiceNotAllowedAsItem() {
        for (int id : List.of(SampleOrder.LABOR_ID, SampleOrder.LABOR_OVERTIME_ID, SampleOrder.WAIT_FEE_ID)) {
            reject(v1().extras(List.of(new ServiceItem(id, BigDecimal.ONE))).build(),
                    ErrorCode.ERR_PRICE_SYSTEM_SERVICE_NOT_ALLOWED);
            reject(v1().materials(List.of(new ServiceItem(id, BigDecimal.ONE))).build(),
                    ErrorCode.ERR_PRICE_SYSTEM_SERVICE_NOT_ALLOWED);
        }
    }

    // ---------- Khoản ngoài bảng giá ----------

    private static OffCatalogItem.OffCatalogItemBuilder fridge() {
        return OffCatalogItem.builder().name("Thêm tủ lạnh 2 cánh").category(QuoteItemCategory.SURCHARGE)
                .unit("món").quantity(BigDecimal.ONE).unitPrice(new BigDecimal("120000")).note("Phát sinh hiện trường");
    }

    @Test
    @DisplayName("Khoản ngoài bảng giá thiếu ghi chú → ERR_PRICE_OFF_CATALOG_INVALID")
    void offCatalogMissingNote() {
        reject(v1().offCatalog(List.of(fridge().note(" ").build())).build(), ErrorCode.ERR_PRICE_OFF_CATALOG_INVALID);
    }

    @Test
    @DisplayName("Khoản ngoài bảng giá số lượng hoặc đơn giá ≤ 0 → ERR_PRICE_OFF_CATALOG_INVALID")
    void offCatalogAmountNotPositive() {
        assertMessage(reject(v1().offCatalog(List.of(fridge().quantity(BigDecimal.ZERO).build())).build(),
                ErrorCode.ERR_PRICE_OFF_CATALOG_INVALID), "số lượng");
        assertMessage(reject(v1().offCatalog(List.of(fridge().unitPrice(BigDecimal.ZERO).build())).build(),
                ErrorCode.ERR_PRICE_OFF_CATALOG_INVALID), "đơn giá");
    }

    // ---------- Tiền ----------

    @Test
    @DisplayName("Giảm giá âm → ERR_PRICE_DISCOUNT_INVALID")
    void negativeDiscount() {
        reject(v1().discountAmount(new BigDecimal("-1")).build(), ErrorCode.ERR_PRICE_DISCOUNT_INVALID);
    }

    @Test
    @DisplayName("Số cọc giữ nguyên âm → ERR_PRICE_DEPOSIT_INVALID")
    void negativeLockedDeposit() {
        reject(v1().lockedDeposit(new BigDecimal("-1")).build(), ErrorCode.ERR_PRICE_DEPOSIT_INVALID);
    }

    @Test
    @DisplayName("Số cọc giữ nguyên lớn hơn tổng sau giảm → ERR_PRICE_DEPOSIT_INVALID; bằng tổng → hợp lệ")
    void lockedDepositGreaterThanFinal() {
        assertMessage(reject(v1().lockedDeposit(new BigDecimal("2188001")).build(), ErrorCode.ERR_PRICE_DEPOSIT_INVALID),
                "lớn hơn tổng báo giá sau giảm 2.188.000");
        assertDoesNotThrow(() -> QuotePricingEngine.price(v1().lockedDeposit(new BigDecimal("2188000")).build(), BOOK));
    }
}
