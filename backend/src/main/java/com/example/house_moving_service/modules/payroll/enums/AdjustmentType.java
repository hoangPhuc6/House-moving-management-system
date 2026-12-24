package com.example.house_moving_service.modules.payroll.enums;

/** Khoản cộng / trừ thêm trong bảng lương. Không có loại phạt: luật cấm phạt tiền thay kỷ luật lao động. */
public enum AdjustmentType {
    /** Thưởng: khoản cộng duy nhất. */
    BONUS,
    /** Trừ lại tiền đã tạm ứng. */
    ADVANCE,
    /** Bồi thường tài sản công ty, mỗi tháng tối đa 30% lương sau bảo hiểm và thuế. */
    DAMAGE,
    /** Bảo hiểm bắt buộc phần nhân viên đóng. */
    INSURANCE,
    /** Thuế thu nhập cá nhân. */
    TAX;

    public boolean isDeduction() {
        return this != BONUS;
    }
}
