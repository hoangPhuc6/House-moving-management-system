package com.example.house_moving_service.modules.pricing.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cách làm tròn km của engine, đặt ở một chỗ duy nhất: đổi quy tắc thì chỉ sửa ở đây.
 * Quy tắc hiện tại (theo schema của leader): làm tròn lên số nguyên, áp cho mọi số km engine nhận
 * (điểm đi → điểm đến, bãi → điểm đi, bãi → điểm đến). Ví dụ 14 → 14, 14,1 → 15, 14,3 → 15.
 */
public final class KmRounding {

    private KmRounding() {
    }

    public static BigDecimal round(BigDecimal km) {
        return km.setScale(0, RoundingMode.CEILING);
    }
}
