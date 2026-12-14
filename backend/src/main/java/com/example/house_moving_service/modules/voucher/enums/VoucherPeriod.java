package com.example.house_moving_service.modules.voucher.enums;

/** Voucher đang ở đâu so với thời gian hiệu lực [starts_at, ends_at], dùng để lọc danh sách. */
public enum VoucherPeriod {
    UPCOMING,
    RUNNING,
    ENDED
}
