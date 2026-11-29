package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Phí chờ khách ở hiện trường. Không nằm trong báo giá: phần vận chuyển ghi kết quả vào moving_schedules.wait_fee.
 * Hàm thuần: không đọc DB.
 *
 * <p>Phí chờ = max(0, số phút chờ − wait_free_minutes) × giá WAIT_FEE (1 giờ) / 60, làm tròn theo đồng.
 * Tính theo từng phút, không làm tròn lên theo giờ. Ví dụ chờ 50 phút, miễn phí 30, giá 150.000/giờ
 * → 20 phút × 150.000 / 60 = 50.000.
 */
public final class WaitFeeCalculator {

    private static final BigDecimal SIXTY = new BigDecimal("60");

    private WaitFeeCalculator() {
    }

    public static BigDecimal waitFee(int waitingMinutes, PriceBook book) {
        if (waitingMinutes < 0) {
            throw new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT, "số phút chờ không được âm");
        }
        int chargedMinutes = waitingMinutes - book.settings().waitFreeMinutes();
        // Trong thời gian miễn phí thì không cần giá phí chờ
        if (chargedMinutes <= 0) {
            return BigDecimal.ZERO;
        }
        ServicePrice waitFee = PriceBookLookup.systemService(book, SystemServiceCode.WAIT_FEE);
        if (!waitFee.active()) {
            throw new AppException(ErrorCode.ERR_PRICE_SERVICE_INACTIVE, waitFee.name());
        }
        return BigDecimal.valueOf(chargedMinutes).multiply(waitFee.price())
                .divide(SIXTY, 0, RoundingMode.HALF_UP);
    }
}
