package com.example.house_moving_service.modules.voucher.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Kết quả kiểm mã voucher cho khách, kèm câu báo hiển thị cho khách. */
@Getter
@RequiredArgsConstructor
public enum VoucherCheckResult {
    VALID("Mã voucher dùng được"),
    NOT_FOUND("Mã voucher không tồn tại"),
    INACTIVE("Chương trình khuyến mãi đã dừng"),
    NOT_STARTED("Chương trình khuyến mãi chưa bắt đầu"),
    ENDED("Chương trình khuyến mãi đã kết thúc"),
    WRONG_SERVICE_MODE("Mã voucher không áp dụng cho gói dịch vụ này"),
    TOTAL_LIMIT_REACHED("Mã voucher đã hết lượt sử dụng"),
    CUSTOMER_LIMIT_REACHED("Bạn đã dùng hết số lượt của mã voucher này");

    private final String message;
}
