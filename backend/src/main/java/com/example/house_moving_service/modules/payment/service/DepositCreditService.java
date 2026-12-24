package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.dto.response.ApplyDepositCreditResponse;
import com.example.house_moving_service.modules.payment.dto.response.DepositCreditResponse;

import java.util.List;

/** Khách xem và dùng khoản cọc bảo lưu. */
public interface DepositCreditService {

    /** Các khoản còn hạn của khách, sắp hết hạn trước. */
    List<DepositCreditResponse> findUsable(Long customerUserId);

    /**
     * Dùng mọi khoản bảo lưu còn hạn cho cọc của đơn. Đủ cọc thì chốt đơn luôn (như đã chuyển cọc); chưa đủ thì giữ chỗ
     * và khách chuyển phần còn thiếu, lúc nhận tiền hệ thống mới trừ khoản bảo lưu.
     * Đơn không chờ cọc → 7004; không có khoản nào → 7010.
     */
    ApplyDepositCreditResponse apply(Integer bookingId, Long customerUserId);

    /** Thôi dùng khoản bảo lưu cho đơn (chỉ khi đơn chưa chốt cọc). */
    void release(Integer bookingId, Long customerUserId);
}
