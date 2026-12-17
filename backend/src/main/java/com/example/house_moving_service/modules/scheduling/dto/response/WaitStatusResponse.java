package com.example.house_moving_service.modules.scheduling.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

/**
 * Đồng hồ chờ khách của chuyến.
 *
 * @param running        đồng hồ đang chạy
 * @param runningMinutes số phút của lần chờ đang chạy (làm tròn xuống); đồng hồ dừng thì 0
 * @param waitingMinutes tổng số phút các lần chờ đã dừng
 * @param waitFee        phí chờ đã ghi, tính theo waitingMinutes (lần đang chạy chưa được cộng)
 * @param estimatedFee   phí chờ tạm tính nếu dừng ngay bây giờ (waitingMinutes + runningMinutes); đồng hồ dừng thì
 *                       bằng waitFee
 * @param freeMinutes    số phút chờ miễn phí (pricing_settings.wait_free_minutes), tính trên tổng các lần chờ
 */
@Builder
public record WaitStatusResponse(
        boolean running,
        int runningMinutes,
        int waitingMinutes,
        BigDecimal waitFee,
        BigDecimal estimatedFee,
        int freeMinutes
) {
}
