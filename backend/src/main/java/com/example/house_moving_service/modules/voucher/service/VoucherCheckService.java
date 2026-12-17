package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherCheckResponse;

/** Khách kiểm mã voucher trước khi đặt đơn. Chỉ đọc, không giữ lượt. */
public interface VoucherCheckService {

    /**
     * Kiểm theo thứ tự: tồn tại → đang bật → trong thời gian hiệu lực → đúng gói (khi có {@code serviceMode})
     * → còn lượt tổng → còn lượt của khách. Mã không dùng được vẫn trả 200, valid = false kèm lý do.
     *
     * @param serviceMode gói khách định đặt; null = bỏ qua bước kiểm gói
     * @param userId      users.id của khách đang đăng nhập, dùng đếm lượt của khách
     */
    VoucherCheckResponse check(String code, ServiceMode serviceMode, Long userId);
}
