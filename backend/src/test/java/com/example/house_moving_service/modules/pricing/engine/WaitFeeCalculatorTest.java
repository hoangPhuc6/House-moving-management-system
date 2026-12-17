package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 30 phút đầu miễn phí; phí chờ 150.000 / giờ. */
class WaitFeeCalculatorTest {

    private static final PriceBook BOOK = SampleOrder.priceBook();

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "mong đợi " + expected + ", được " + actual);
    }

    private static PriceBook bookWithWaitFee(BigDecimal price, boolean active) {
        List<ServicePrice> services = BOOK.servicesById().values().stream()
                .map(s -> "WAIT_FEE".equals(s.code())
                        ? ServicePrice.builder()
                                .id(s.id())
                                .code(s.code())
                                .name(s.name())
                                .unit(s.unit())
                                .price(price)
                                .typeCode(s.typeCode())
                                .active(active)
                                .build()
                        : s)
                .toList();
        return PriceBook.of(BOOK.settings(), services, BOOK.vehicleTypesById().values());
    }

    @ParameterizedTest(name = "chờ {0} phút → {1}")
    @CsvSource({
            // đơn mẫu: 20 phút tính tiền × 150.000 / 60
            "50,  50000",
            "20,  0",
            // đúng bằng thời gian miễn phí
            "30,  0",
            "0,   0",
            // phút đầu tiên vượt: 150.000 / 60
            "31,  2500",
            // vượt 1 giờ
            "90,  150000",
            "105, 187500"
    })
    @DisplayName("Phí chờ theo phút, sau 30 phút miễn phí")
    void waitFee(int minutes, String expected) {
        assertMoney(expected, QuotePricingEngine.waitFee(minutes, BOOK));
    }

    @Test
    @DisplayName("Đổi cấu hình: miễn phí 0 phút → chờ 20 phút = 50.000; miễn phí 60 phút → chờ 50 phút = 0")
    void otherFreeMinutes() {
        PriceBook noFree = PriceBook.of(BOOK.settings().toBuilder().waitFreeMinutes(0).build(),
                BOOK.servicesById().values(), BOOK.vehicleTypesById().values());
        assertMoney("50000", WaitFeeCalculator.waitFee(20, noFree));

        PriceBook freeHour = PriceBook.of(BOOK.settings().toBuilder().waitFreeMinutes(60).build(),
                BOOK.servicesById().values(), BOOK.vehicleTypesById().values());
        assertMoney("0", WaitFeeCalculator.waitFee(50, freeHour));
    }

    @Test
    @DisplayName("Làm tròn theo đồng: 100.000 / giờ, vượt 1 phút = 1.666,67 → 1.667")
    void rounding() {
        BigDecimal fee = WaitFeeCalculator.waitFee(31, bookWithWaitFee(new BigDecimal("100000"), true));
        assertMoney("1667", fee);
        assertEquals(0, fee.scale());
    }

    @Test
    @DisplayName("Số phút chờ âm → ERR_PRICE_INVALID_INPUT")
    void negativeMinutes() {
        assertEquals(ErrorCode.ERR_PRICE_INVALID_INPUT,
                assertThrows(AppException.class, () -> WaitFeeCalculator.waitFee(-1, BOOK)).getErrorCode());
    }

    @Test
    @DisplayName("Thiếu dịch vụ WAIT_FEE: chờ trong thời gian miễn phí vẫn ra 0; vượt thì ERR_PRICE_SYSTEM_SERVICE_MISSING")
    void missingWaitFeeService() {
        PriceBook noWaitFee = PriceBook.of(BOOK.settings(),
                BOOK.servicesById().values().stream().filter(s -> !"WAIT_FEE".equals(s.code())).toList(),
                BOOK.vehicleTypesById().values());

        assertMoney("0", WaitFeeCalculator.waitFee(25, noWaitFee));
        assertEquals(ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING,
                assertThrows(AppException.class, () -> WaitFeeCalculator.waitFee(50, noWaitFee)).getErrorCode());
    }

    @Test
    @DisplayName("Dịch vụ WAIT_FEE đã tắt → ERR_PRICE_SERVICE_INACTIVE")
    void inactiveWaitFeeService() {
        PriceBook inactive = bookWithWaitFee(new BigDecimal("150000"), false);
        assertEquals(ErrorCode.ERR_PRICE_SERVICE_INACTIVE,
                assertThrows(AppException.class, () -> WaitFeeCalculator.waitFee(50, inactive)).getErrorCode());
    }
}
