package com.example.house_moving_service.modules.pricing.engine;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Engine mới phải tính đơn mẫu ra đúng {@link SampleOrder}. Đây là test viết trước cho engine:
 * hiện engine chưa có đầu vào / đầu ra mới nên chưa gọi được.
 *
 * <p>Để @Disabled thay vì để đỏ, vì test đỏ sẽ làm hỏng lệnh build và test chung của cả nhóm.
 * Khi engine mới xong: dựng đầu vào từ {@link SampleOrder}, gọi engine, so từng dòng với
 * {@link SampleOrder#v1Lines()} / {@link SampleOrder#v2Lines()} và so tổng, cọc; rồi bỏ @Disabled.
 */
@Disabled("Chờ engine tính giá mới có đầu vào / đầu ra; bỏ @Disabled khi engine xong")
class SampleOrderPricingTest {

    @Test
    @DisplayName("v1: đúng 8 dòng như đặc tả, tổng 2.478.000, cọc 495.600")
    void v1() {
        fail("Chưa có engine mới để gọi");
    }

    @Test
    @DisplayName("v2: thêm dòng ngoài bảng giá \"Thêm tủ lạnh 2 cánh\" 120.000 và giữ cọc cũ → tổng 2.598.000, cọc 495.600")
    void v2() {
        fail("Chưa có engine mới để gọi");
    }
}
