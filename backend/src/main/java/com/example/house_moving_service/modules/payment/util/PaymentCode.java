package com.example.house_moving_service.modules.payment.util;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mã thanh toán dùng làm nội dung chuyển khoản: mã đơn bỏ dấu gạch (BK-2026-0001 → BK20260001), vì nhiều ngân hàng
 * tự xóa ký tự đặc biệt trong nội dung chuyển khoản.
 */
public final class PaymentCode {

    // BK + năm (4 số) + số thứ tự (từ 4 số); không phân biệt hoa thường vì ngân hàng có thể đổi
    private static final Pattern CODE = Pattern.compile("BK-?(\\d{4})-?(\\d{4,})", Pattern.CASE_INSENSITIVE);

    private PaymentCode() {
    }

    /** BK-2026-0001 → BK20260001. */
    public static String fromBookingCode(String bookingCode) {
        if (bookingCode == null) {
            return null;
        }
        return bookingCode.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    /**
     * Tìm mã trong các chuỗi theo thứ tự (trường code SePay đã tách, rồi tới nội dung chuyển khoản) và đổi về mã đơn
     * BK-YYYY-NNNN. Không thấy thì empty.
     */
    public static Optional<String> findBookingCode(String... texts) {
        if (texts == null) {
            return Optional.empty();
        }
        for (String text : texts) {
            if (text == null || text.isBlank()) {
                continue;
            }
            Matcher matcher = CODE.matcher(text);
            if (matcher.find()) {
                return Optional.of("BK-" + matcher.group(1) + "-" + matcher.group(2));
            }
        }
        return Optional.empty();
    }
}
