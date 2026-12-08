package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.entity.Voucher;

/**
 * Kiểm mã voucher và giữ lượt khi đặt đơn. Không có hàm tăng / trả lượt: lượt đã dùng đếm từ bookings.voucher_id,
 * đơn CANCELLED / EXPIRED tự trả lượt. Phần báo giá tính số giảm qua {@link VoucherLookupService}.
 */
public interface VoucherService {

    /**
     * Tìm voucher theo mã (đã chuẩn hóa trim + upper-case) và kiểm tra còn hiệu lực.
     *
     * @throws com.example.house_moving_service.common.exception.AppException
     *         ERR_VOUCHER_NOT_FOUND nếu không tồn tại, ERR_VOUCHER_EXPIRED nếu bị tắt hoặc ngoài thời gian hiệu lực
     */
    Voucher getValidVoucher(String code);

    /**
     * Khóa dòng voucher (SELECT ... FOR UPDATE) đến hết transaction rồi kiểm: đang bật, trong hạn, đúng gói, còn lượt
     * tổng, còn lượt của khách. Bên gọi lưu bookings.voucher_id trong cùng transaction là giữ được lượt; hai khách đặt
     * cùng lúc không vượt giới hạn. Bắt buộc gọi trong transaction đang mở.
     *
     * @param customerUserId users.id của khách đặt đơn
     * @throws com.example.house_moving_service.common.exception.AppException
     *         ERR_VOUCHER_NOT_FOUND, ERR_VOUCHER_EXPIRED (đã tắt, chưa tới hạn hoặc hết hạn),
     *         ERR_VOUCHER_WRONG_SERVICE_MODE, ERR_VOUCHER_LIMIT_REACHED (hết lượt tổng),
     *         ERR_VOUCHER_CUSTOMER_LIMIT_REACHED
     */
    Voucher lockForBooking(String code, ServiceMode serviceMode, Long customerUserId);

    Voucher getReference(Integer id);
}
