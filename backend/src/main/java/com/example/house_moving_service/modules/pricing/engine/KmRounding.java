package com.example.house_moving_service.modules.pricing.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cách làm tròn km của engine, đặt ở một chỗ duy nhất: đổi quy tắc thì chỉ sửa ở đây.
 * Quy tắc hiện tại: làm tròn theo toán học về số nguyên (từ ,5 trở lên thì làm tròn lên, dưới ,5 thì làm tròn
 * xuống), áp cho mọi số km engine nhận (điểm đi → điểm đến, bãi → điểm đi, bãi → điểm đến).
 * Ví dụ 14,3 → 14; 14,5 → 15; 20,01 → 20. Không làm tròn lên như schema gốc vì thiệt cho khách
 * (20,01 km thành 21 km).
 */
public final class KmRounding {

    private KmRounding() {
    }

    public static BigDecimal round(BigDecimal km) {
        return km.setScale(0, RoundingMode.HALF_UP);
    }
}
