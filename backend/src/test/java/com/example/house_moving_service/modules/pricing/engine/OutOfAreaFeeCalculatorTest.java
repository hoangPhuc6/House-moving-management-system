package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.SampleOrder.ExpectedLine;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bán kính phục vụ 20 km; xe 2 tấn 7.000 / km ngoài vùng. */
class OutOfAreaFeeCalculatorTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

    private static List<Line> lines(String toPickup, String toDropoff, int trucks) {
        return OutOfAreaFeeCalculator.lines(PricingInput.builder()
                .depotToPickupKm(toPickup == null ? null : new BigDecimal(toPickup))
                .depotToDropoffKm(toDropoff == null ? null : new BigDecimal(toDropoff))
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, trucks)))
                .build(), BOOK);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", được " + actual);
    }

    @Test
    @DisplayName("Đơn mẫu, một đầu vượt: điểm đến 24 km → 4 km × 7.000 = 28.000, đúng từng cột như đặc tả")
    void sampleOrder_oneSide() {
        ExpectedLine expected = SampleOrder.v1Lines().get(1);
        List<Line> lines = OutOfAreaFeeCalculator.lines(SampleOrder.v1Input(), BOOK);

        assertEquals(1, lines.size());
        Line line = lines.get(0);
        assertEquals(QuoteItemCategory.valueOf(expected.category()), line.category());
        assertEquals(SampleOrder.TWO_TON_ID, line.vehicleTypeId());
        assertNull(line.serviceId());
        assertEquals(expected.itemName(), line.itemName());
        assertEquals("km", line.unit());
        assertMoney(expected.quantity().toPlainString(), line.quantity());
        assertMoney(expected.unitPrice().toPlainString(), line.unitPrice());
        assertMoney(expected.lineAmount().toPlainString(), line.lineAmount());
        assertFalse(line.isOffCatalog());
        assertEquals(expected.note(), line.note());
    }

    @Test
    @DisplayName("Hai đầu vượt: điểm đi 25 km (vượt 5) + điểm đến 24 km (vượt 4) → 9 km × 7.000 = 63.000")
    void bothSides() {
        Line line = lines("25", "24", 1).get(0);

        assertMoney("9", line.quantity());
        assertMoney("63000", line.lineAmount());
        assertEquals("Điểm đi cách bãi 25 km, vượt 5 km; điểm đến cách bãi 24 km, vượt 4 km; tổng vượt 9 km", line.note());
    }

    @Test
    @DisplayName("2 xe cùng loại: 4 km × 2 xe × 7.000 = 56.000, 1 dòng, số lượng 8 km")
    void twoTrucks() {
        List<Line> lines = lines("6", "24", 2);

        assertEquals(1, lines.size());
        assertMoney("8", lines.get(0).quantity());
        assertMoney("7000", lines.get(0).unitPrice());
        assertMoney("56000", lines.get(0).lineAmount());
        assertEquals("Điểm đến cách bãi 24 km, vượt 4 km × 2 xe", lines.get(0).note());
    }

    @Test
    @DisplayName("Không vượt (kể cả đúng bằng bán kính 20 km): không có dòng")
    void notOver() {
        assertTrue(lines("6", "15", 1).isEmpty());
        assertTrue(lines("20", "20", 1).isEmpty());
        assertTrue(lines("0", "0", 1).isEmpty());
    }

    @Test
    @DisplayName("Km từ bãi lẻ được làm tròn trước khi trừ bán kính: 23,6 → 24 km vượt 4 km; 23,4 → 23 km vượt 3 km")
    void roundsDepotKm() {
        Line line = lines("6", "23.6", 1).get(0);

        assertMoney("4", line.quantity());
        assertEquals("Điểm đến cách bãi 24 km (23,6 km làm tròn), vượt 4 km", line.note());
        assertMoney("3", lines("6", "23.4", 1).get(0).quantity());
        // Biên bán kính 20 km: 20,4 → 20 không vượt; 20,5 → 21 vượt 1 km
        assertTrue(lines("20.4", "6", 1).isEmpty());
        assertMoney("1", lines("20.5", "6", 1).get(0).quantity());
    }

    @Test
    @DisplayName("Nhiều loại xe: mỗi loại 1 dòng với giá ngoài vùng của loại đó")
    void severalTypes() {
        VehiclePrice small = VehiclePrice.builder()
                .id(1)
                .name("Xe tải 1.25 tấn")
                .minFare(new BigDecimal("100000"))
                .outOfAreaPricePerKm(new BigDecimal("5000"))
                .maxWorkers(2)
                .active(true)
                .tiers(List.of(PriceBook.Tier.builder().fromKm(BigDecimal.ZERO).pricePerKm(new BigDecimal("20000")).build()))
                .build();
        PriceBook book = PriceBook.of(BOOK.settings(), BOOK.servicesById().values(),
                List.of(small, BOOK.vehicleType(SampleOrder.TWO_TON_ID).orElseThrow()));

        List<Line> lines = OutOfAreaFeeCalculator.lines(PricingInput.builder()
                .depotToPickupKm(new BigDecimal("6")).depotToDropoffKm(new BigDecimal("24"))
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1), new VehicleItem(1, 1))).build(), book);

        assertEquals(List.of("Phí ngoài vùng, xe tải 2 tấn", "Phí ngoài vùng, xe tải 1.25 tấn"),
                lines.stream().map(Line::itemName).toList());
        assertMoney("28000", lines.get(0).lineAmount());
        assertMoney("20000", lines.get(1).lineAmount());
    }

    @Test
    @DisplayName("Thiếu km từ bãi ở một đầu: chỉ tính đầu còn lại; thiếu cả hai: không có dòng")
    void missingDepotKm() {
        assertMoney("4", lines(null, "24", 1).get(0).quantity());
        assertTrue(lines(null, null, 1).isEmpty());
    }

    @Test
    @DisplayName("Không chọn xe: không có dòng dù vượt bán kính")
    void noVehicles() {
        assertTrue(OutOfAreaFeeCalculator.lines(PricingInput.builder()
                .depotToPickupKm(new BigDecimal("30")).depotToDropoffKm(new BigDecimal("30")).build(), BOOK).isEmpty());
    }

    @Test
    @DisplayName("Loại xe không có trong bảng giá → ERR_PRICE_VEHICLE_TYPE_UNKNOWN")
    void missingType() {
        PricingInput input = PricingInput.builder()
                .depotToPickupKm(new BigDecimal("6")).depotToDropoffKm(new BigDecimal("24"))
                .vehicles(List.of(new VehicleItem(99, 1))).build();

        assertEquals(ErrorCode.ERR_PRICE_VEHICLE_TYPE_UNKNOWN,
                assertThrows(AppException.class, () -> OutOfAreaFeeCalculator.lines(input, BOOK)).getErrorCode());
    }
}
