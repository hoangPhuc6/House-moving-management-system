package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bảng giá mẫu: nhân công 160.000 / người đã gồm 2 giờ, giờ thêm 80.000 / người·giờ; xe 2 tấn tối đa 4 người. */
class TruckOnlyPricingInputBuilderTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();
    private static final PricingSettingsSnapshot SETTINGS = BOOK.settings();
    private static final RouteDistances ROUTE = RouteDistances.builder()
            .distanceKm(new BigDecimal("14.3")).depotToPickupKm(new BigDecimal("6"))
            .depotToDropoffKm(new BigDecimal("24")).serviceRadiusKm(new BigDecimal("20")).outOfServiceArea(true)
            .build();

    private static TruckOnlyOrder.TruckOnlyOrderBuilder order() {
        return TruckOnlyOrder.builder()
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1)))
                .workers(3)
                .rentalHours(new BigDecimal("2"));
    }

    private static List<Line> labor(String rentalHours) {
        PricingInput input = TruckOnlyPricingInputBuilder.build(order().rentalHours(new BigDecimal(rentalHours)).build(),
                ROUTE, SETTINGS);
        return QuotePricingEngine.price(input, BOOK).lines().stream()
                .filter(l -> l.category() == QuoteItemCategory.LABOR).toList();
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", được " + actual);
    }

    private static void assertRentalHoursRejected(BigDecimal hours, String reason) {
        AppException ex = assertThrows(AppException.class,
                () -> TruckOnlyPricingInputBuilder.validateRentalHours(hours, SETTINGS));
        assertEquals(ErrorCode.ERR_PRICE_RENTAL_HOURS_INVALID, ex.getErrorCode());
        assertTrue(ex.getMessage().contains(reason), ex.getMessage());
    }

    @Test
    @DisplayName("Dựng đầu vào: giờ dự kiến = số giờ thuê; km, xe, số người, số lầu chép sang; không mua vật tư thì danh sách rỗng")
    void build() {
        PricingInput input = TruckOnlyPricingInputBuilder.build(
                order().rentalHours(new BigDecimal("3.5")).floorsFrom(4).build(), ROUTE, SETTINGS);

        assertNumber("3.5", input.estimatedHours());
        assertNumber("14.3", input.distanceKm());
        assertNumber("6", input.depotToPickupKm());
        assertNumber("24", input.depotToDropoffKm());
        assertEquals(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1)), input.vehicles());
        assertEquals(3, input.workers());
        assertEquals(4, input.floorsFrom());
        assertEquals(0, input.floorsTo());
        assertTrue(input.materials().isEmpty());
        assertTrue(input.extras().isEmpty());
        assertTrue(input.offCatalog().isEmpty());
    }

    @Test
    @DisplayName("Vật tư mua kèm chép sang đầu vào; giá có dòng vật tư 20 thùng × 25.000 = 500.000")
    void materialsPriced() {
        List<ServiceItem> materials = List.of(new ServiceItem(SampleOrder.CARTON_MEDIUM_ID, new BigDecimal("20")));
        PricingInput input = TruckOnlyPricingInputBuilder.build(order().materials(materials).build(), ROUTE, SETTINGS);
        assertEquals(materials, input.materials());

        List<Line> lines = QuotePricingEngine.price(input, BOOK).lines().stream()
                .filter(l -> l.category() == QuoteItemCategory.MATERIAL).toList();
        assertEquals(1, lines.size());
        assertEquals(SampleOrder.CARTON_MEDIUM_ID, lines.get(0).serviceId());
        assertNumber("500000", lines.get(0).lineAmount());
    }

    @Test
    @DisplayName("Vật tư mua kèm phải là nhóm đóng gói: chọn tháo lắp → 3017")
    void materialMustBePacking() {
        PricingInput input = TruckOnlyPricingInputBuilder.build(order()
                .materials(List.of(new ServiceItem(SampleOrder.ASSEMBLY_ID, BigDecimal.ONE))).build(), ROUTE, SETTINGS);
        AppException ex = assertThrows(AppException.class, () -> QuotePricingEngine.price(input, BOOK));
        assertEquals(ErrorCode.ERR_PRICE_MATERIAL_NOT_PACKING, ex.getErrorCode());
    }

    @Test
    @DisplayName("Thuê 2 giờ (đúng giờ tối thiểu), 3 người → chỉ có dòng nhân công 3 × 160.000 = 480.000, không có giờ thêm")
    void twoHours() {
        List<Line> lines = labor("2");
        assertEquals(1, lines.size());
        assertNumber("480000", lines.get(0).lineAmount());
    }

    @Test
    @DisplayName("Thuê 4 giờ, 3 người → nhân công 480.000 + giờ thêm 2 giờ × 3 người = 6 người·giờ × 80.000 = 480.000")
    void fourHours() {
        List<Line> lines = labor("4");
        assertEquals(2, lines.size());
        assertNumber("480000", lines.get(0).lineAmount());
        assertNumber("6", lines.get(1).quantity());
        assertNumber("480000", lines.get(1).lineAmount());
        assertEquals("3 người × 2 giờ (dự kiến 4h)", lines.get(1).note());
    }

    @Test
    @DisplayName("Có số lầu nhưng không có dòng phụ phí nào; số lầu vẫn ghi trong căn cứ báo giá")
    void floorsAreBasisOnly() {
        PricingResult r = QuotePricingEngine.price(
                TruckOnlyPricingInputBuilder.build(order().floorsFrom(5).floorsTo(3).build(), ROUTE, SETTINGS), BOOK);

        assertTrue(r.lines().stream().noneMatch(l -> l.category() == QuoteItemCategory.SURCHARGE));
        assertEquals(5, r.basis().floorsFrom());
        assertEquals(3, r.basis().floorsTo());
    }

    @ParameterizedTest(name = "{0} giờ hợp lệ")
    @ValueSource(strings = {"2", "2.5", "3", "7.5", "24"})
    @DisplayName("Số giờ thuê hợp lệ: từ 2 đến 24 giờ, bước 0,5 giờ")
    void validRentalHours(String hours) {
        assertDoesNotThrow(() -> TruckOnlyPricingInputBuilder.validateRentalHours(new BigDecimal(hours), SETTINGS));
    }

    @Test
    @DisplayName("Số giờ thuê sai → 3018: thiếu, dưới 2 giờ, trên 24 giờ, không theo bước 0,5 giờ")
    void invalidRentalHours() {
        assertRentalHoursRejected(null, "phải chọn số giờ thuê");
        assertRentalHoursRejected(new BigDecimal("1.5"), "thuê tối thiểu 2 giờ, đang chọn 1,5 giờ");
        assertRentalHoursRejected(new BigDecimal("24.5"), "thuê tối đa 24 giờ");
        assertRentalHoursRejected(new BigDecimal("2.25"), "bước 0,5 giờ");
    }

    @Test
    @DisplayName("Giờ tối thiểu theo cấu hình: Admin đặt 3 giờ thì thuê 2,5 giờ bị từ chối")
    void minimumFollowsSettings() {
        PricingSettingsSnapshot threeHours = SETTINGS.toBuilder().laborIncludedHours(new BigDecimal("3")).build();
        assertThrows(AppException.class,
                () -> TruckOnlyPricingInputBuilder.validateRentalHours(new BigDecimal("2.5"), threeHours));
        assertDoesNotThrow(() -> TruckOnlyPricingInputBuilder.validateRentalHours(new BigDecimal("3"), threeHours));
    }

    @Test
    @DisplayName("Dựng đầu vào cũng kiểm số giờ thuê (3018) trước mọi thứ khác")
    void buildChecksRentalHours() {
        AppException ex = assertThrows(AppException.class,
                () -> TruckOnlyPricingInputBuilder.build(order().rentalHours(null).vehicles(List.of()).build(), ROUTE, SETTINGS));
        assertEquals(ErrorCode.ERR_PRICE_RENTAL_HOURS_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("Không có xe hoặc số người bốc vác âm → 3001")
    void needsVehicle() {
        assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, assertThrows(AppException.class,
                () -> TruckOnlyPricingInputBuilder.build(order().vehicles(List.of()).build(), ROUTE, SETTINGS)).getErrorCode());
        assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, assertThrows(AppException.class,
                () -> TruckOnlyPricingInputBuilder.build(order().vehicles(null).build(), ROUTE, SETTINGS)).getErrorCode());
        assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT, assertThrows(AppException.class,
                () -> TruckOnlyPricingInputBuilder.build(order().workers(-1).build(), ROUTE, SETTINGS)).getErrorCode());
    }

    @Test
    @DisplayName("Chỉ thuê xe, không thuê bốc vác (0 hoặc trống): tài xế chỉ lái, tiền lái nằm trong tiền xe → không có dòng nhân công")
    void noLoaders() {
        for (Integer workers : new Integer[]{0, null}) {
            PricingResult r = QuotePricingEngine.price(
                    TruckOnlyPricingInputBuilder.build(order().workers(workers).rentalHours(new BigDecimal("4")).build(),
                            ROUTE, SETTINGS), BOOK);

            assertTrue(r.lines().stream().noneMatch(l -> l.category() == QuoteItemCategory.LABOR));
            assertTrue(r.lines().stream().anyMatch(l -> l.category() == QuoteItemCategory.VEHICLE));
            assertEquals(0, r.basis().workers());
        }
    }

    @Test
    @DisplayName("Chọn 1 người bốc vác với 1 xe: tài xế làm luôn, tính tiền 1 người × 160.000")
    void oneLoaderIsTheDriver() {
        List<Line> labor = QuotePricingEngine.price(
                TruckOnlyPricingInputBuilder.build(order().workers(1).build(), ROUTE, SETTINGS), BOOK).lines().stream()
                .filter(l -> l.category() == QuoteItemCategory.LABOR).toList();
        assertEquals(1, labor.size());
        assertNumber("1", labor.get(0).quantity());
        assertNumber("160000", labor.get(0).lineAmount());
    }
}
