package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.modules.pricing.engine.SampleOrder.ExpectedLine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kiểm tra dữ liệu đơn mẫu chép từ đặc tả có tự khớp với nhau không (trước khi đem so với engine):
 * mỗi dòng = số lượng × đơn giá, cộng các dòng ra đúng tổng, cọc đúng 20%.
 */
class SampleOrderSpecTest {

    private static BigDecimal sum(List<ExpectedLine> lines) {
        return lines.stream().map(ExpectedLine::lineAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName("v1: đúng 8 dòng, mỗi dòng = số lượng × đơn giá, tổng 2.478.000, cọc 20% = 495.600")
    void v1() {
        List<ExpectedLine> lines = SampleOrder.v1Lines();

        assertEquals(8, lines.size());
        lines.forEach(l -> assertEquals(0, l.quantity().multiply(l.unitPrice()).compareTo(l.lineAmount()), l.itemName()));
        lines.forEach(l -> assertFalse(l.isOffCatalog(), l.itemName()));
        assertEquals(0, SampleOrder.V1_AMOUNT.compareTo(sum(lines)));
        assertEquals(0, SampleOrder.V1_DEPOSIT.compareTo(SampleOrder.deposit(SampleOrder.V1_AMOUNT)));
    }

    @Test
    @DisplayName("v2: 8 dòng của v1 + dòng tủ lạnh ngoài bảng giá 120.000, tổng 2.598.000, giữ cọc 495.600")
    void v2() {
        List<ExpectedLine> lines = SampleOrder.v2Lines();

        assertEquals(9, lines.size());
        assertEquals(SampleOrder.v1Lines(), lines.subList(0, 8));
        ExpectedLine fridge = lines.get(8);
        assertTrue(fridge.isOffCatalog());
        assertNotNull(fridge.note(), "khoản ngoài bảng giá bắt buộc có note");
        assertEquals(0, new BigDecimal("120000").compareTo(fridge.lineAmount()));

        assertEquals(0, SampleOrder.V2_AMOUNT.compareTo(sum(lines)));
        // Giữ cọc cũ, không tính lại 20% của 2.598.000 (= 519.600)
        assertEquals(0, SampleOrder.V1_DEPOSIT.compareTo(SampleOrder.V2_DEPOSIT));
    }

    @Test
    @DisplayName("Các dòng tính được tay từ đầu vào và bảng giá mẫu ra đúng số trong đặc tả")
    void linesFollowFromInputAndPriceBook() {
        List<ExpectedLine> lines = SampleOrder.v1Lines();

        // Xe: 10 km × 30.000 + 4 km × 20.000 = 380.000, lớn hơn giá tối thiểu 150.000
        BigDecimal vehicle = BigDecimal.TEN.multiply(SampleOrder.TWO_TON_TIER_1)
                .add(SampleOrder.DISTANCE_KM.subtract(BigDecimal.TEN).multiply(SampleOrder.TWO_TON_TIER_2));
        assertEquals(0, vehicle.compareTo(lines.get(0).unitPrice()));
        assertTrue(vehicle.compareTo(SampleOrder.TWO_TON_MIN_FARE) > 0);

        // Ngoài vùng: điểm đi 6 km không vượt; điểm đến 24 − 20 = 4 km × 7.000
        BigDecimal overKm = SampleOrder.DEPOT_TO_DROPOFF_KM.subtract(SampleOrder.SERVICE_RADIUS_KM);
        assertTrue(SampleOrder.DEPOT_TO_PICKUP_KM.compareTo(SampleOrder.SERVICE_RADIUS_KM) <= 0);
        assertEquals(0, overKm.compareTo(lines.get(1).quantity()));
        assertEquals(0, SampleOrder.TWO_TON_OUT_OF_AREA_PER_KM.compareTo(lines.get(1).unitPrice()));

        // Nhân công 3 người; ngoài giờ (5 − 4) giờ × 3 người
        assertEquals(0, new BigDecimal(SampleOrder.WORKERS).compareTo(lines.get(2).quantity()));
        BigDecimal overtime = SampleOrder.ESTIMATED_HOURS.subtract(SampleOrder.LABOR_INCLUDED_HOURS)
                .multiply(new BigDecimal(SampleOrder.WORKERS));
        assertEquals(0, overtime.compareTo(lines.get(3).quantity()));

        // Lầu: chỉ điểm đi 2 lầu; không có hẻm nên không có dòng hẻm
        assertEquals(0, new BigDecimal(SampleOrder.FLOORS_FROM).compareTo(lines.get(4).quantity()));
        assertEquals(0, SampleOrder.FLOORS_TO);
        assertEquals(0, SampleOrder.ALLEY_FROM_M + SampleOrder.ALLEY_TO_M);
        assertTrue(lines.stream().noneMatch(l -> "SURCHARGE_DEEP_ALLEY".equals(l.serviceCode())));
    }
}
