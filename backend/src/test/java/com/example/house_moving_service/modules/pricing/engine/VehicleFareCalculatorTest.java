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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tiền xe 2 tấn theo bảng giá mẫu: 0–10 km 30.000, 10–30 km 20.000, từ 30 km 15.000, tối thiểu 150.000. */
class VehicleFareCalculatorTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

    private static PricingInput input(String km, int trucks) {
        return PricingInput.builder()
                .distanceKm(new BigDecimal(km))
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, trucks)))
                .build();
    }

    private static Line onlyLine(String km) {
        List<Line> lines = VehicleFareCalculator.lines(input(km, 1), BOOK);
        assertEquals(1, lines.size());
        return lines.get(0);
    }

    @ParameterizedTest(name = "{0} km → {1}")
    @CsvSource({
            // dưới giá tối thiểu: 2 × 30.000 = 60.000 < 150.000
            "2,    150000",
            // đúng mốc bậc 1
            "10,   300000",
            // đơn mẫu: 10 × 30.000 + 4 × 20.000
            "14,   380000",
            // 14,3 km làm tròn xuống 14 km: như đơn mẫu
            "14.3, 380000",
            // 14,6 km làm tròn lên 15 km: 10 × 30.000 + 5 × 20.000
            "14.6, 400000",
            // đủ 3 bậc: 10 × 30.000 + 20 × 20.000 + 5 × 15.000
            "35,   775000"
    })
    @DisplayName("Tiền 1 xe theo bậc km")
    void farePerTruck(String km, String expected) {
        Line line = onlyLine(km);
        assertEquals(new BigDecimal(expected), line.unitPrice());
        assertEquals(new BigDecimal(expected), line.lineAmount());
    }

    @Test
    @DisplayName("Đơn mẫu 14 km: dòng VEHICLE đúng từng cột như đặc tả")
    void sampleOrderLine() {
        ExpectedLine expected = SampleOrder.v1Lines().get(0);
        Line line = VehicleFareCalculator.lines(SampleOrder.v1Input(), BOOK).get(0);

        assertEquals(QuoteItemCategory.valueOf(expected.category()), line.category());
        assertEquals(SampleOrder.TWO_TON_ID, line.vehicleTypeId());
        assertNull(line.serviceId());
        assertEquals(expected.itemName(), line.itemName());
        assertEquals("xe", line.unit());
        assertEquals(0, expected.quantity().compareTo(line.quantity()));
        assertEquals(0, expected.unitPrice().compareTo(line.unitPrice()));
        assertEquals(0, expected.lineAmount().compareTo(line.lineAmount()));
        assertFalse(line.isOffCatalog());
        assertEquals(expected.note(), line.note());
    }

    @Test
    @DisplayName("Note: km lẻ ghi rõ đã làm tròn; dưới giá tối thiểu ghi rõ áp giá tối thiểu")
    void notes() {
        assertEquals("15 km (14,6 km làm tròn): 10 × 30.000 + 5 × 20.000", onlyLine("14.6").note());
        assertEquals("14 km (14,3 km làm tròn): 10 × 30.000 + 4 × 20.000", onlyLine("14.3").note());
        assertEquals("2 km: 2 × 30.000 = 60.000, áp giá tối thiểu 150.000", onlyLine("2").note());
        assertEquals("35 km: 10 × 30.000 + 20 × 20.000 + 5 × 15.000", onlyLine("35").note());
        assertEquals("1 km (0,6 km làm tròn): 1 × 30.000 = 30.000, áp giá tối thiểu 150.000", onlyLine("0.6").note());
        assertEquals("0 km (0,2 km làm tròn): áp giá tối thiểu 150.000", onlyLine("0.2").note());
    }

    @Test
    @DisplayName("0 km: không có bậc nào, tính giá tối thiểu")
    void zeroKm() {
        Line line = onlyLine("0");
        assertEquals(new BigDecimal("150000"), line.unitPrice());
        assertEquals("0 km: áp giá tối thiểu 150.000", line.note());
    }

    @Test
    @DisplayName("2 xe cùng loại: 1 dòng, số lượng 2, thành tiền gấp đôi")
    void twoTrucks() {
        List<Line> lines = VehicleFareCalculator.lines(input("14", 2), BOOK);

        assertEquals(1, lines.size());
        assertEquals(0, new BigDecimal("2").compareTo(lines.get(0).quantity()));
        assertEquals(new BigDecimal("380000"), lines.get(0).unitPrice());
        assertEquals(0, new BigDecimal("760000").compareTo(lines.get(0).lineAmount()));
    }

    @Test
    @DisplayName("Nhiều loại xe: mỗi loại 1 dòng, theo thứ tự đầu vào")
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
        PricingInput input = PricingInput.builder().distanceKm(new BigDecimal("14"))
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1), new VehicleItem(1, 1))).build();

        List<Line> lines = VehicleFareCalculator.lines(input, book);

        assertEquals(List.of("Xe tải 2 tấn", "Xe tải 1.25 tấn"), lines.stream().map(Line::itemName).toList());
        assertEquals(new BigDecimal("280000"), lines.get(1).unitPrice());
        assertTrue(lines.stream().allMatch(l -> l.category() == QuoteItemCategory.VEHICLE));
    }

    @Test
    @DisplayName("Không chọn xe nào: không có dòng VEHICLE")
    void noVehicles() {
        assertTrue(VehicleFareCalculator.lines(PricingInput.builder().distanceKm(BigDecimal.TEN).build(), BOOK).isEmpty());
    }

    @Test
    @DisplayName("Loại xe không có trong bảng giá → ERR_PRICE_VEHICLE_TYPE_UNKNOWN; chưa có bậc giá → ERR_PRICE_VEHICLE_TYPE_NO_TIERS")
    void missingTypeOrTiers() {
        assertEquals(ErrorCode.ERR_PRICE_VEHICLE_TYPE_UNKNOWN, assertThrows(AppException.class, () ->
                VehicleFareCalculator.lines(PricingInput.builder().distanceKm(BigDecimal.TEN)
                        .vehicles(List.of(new VehicleItem(99, 1))).build(), BOOK)).getErrorCode());

        VehiclePrice noTiers = VehiclePrice.builder()
                .id(3)
                .name("Xe tải 5 tấn")
                .minFare(new BigDecimal("250000"))
                .outOfAreaPricePerKm(new BigDecimal("12000"))
                .maxWorkers(6)
                .active(true)
                .tiers(List.of())
                .build();
        assertEquals(ErrorCode.ERR_PRICE_VEHICLE_TYPE_NO_TIERS, assertThrows(AppException.class, () ->
                VehicleFareCalculator.fare(noTiers, BigDecimal.TEN)).getErrorCode());
    }
}
