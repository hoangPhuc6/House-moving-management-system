package com.example.house_moving_service.modules.pricing.engine;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;

/**
 * Định dạng số trong note của dòng báo giá theo kiểu Việt Nam: tiền "30.000", km "14,3".
 */
public final class NoteFormat {

    private NoteFormat() {
    }

    private static DecimalFormat format(String pattern) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols();
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat(pattern, symbols);
    }

    /** 30000 → "30.000"; 1050000.00 → "1.050.000". */
    public static String money(BigDecimal value) {
        return format("#,##0.##").format(value);
    }

    /** 14 → "14"; 14.30 → "14,3". */
    public static String number(BigDecimal value) {
        return format("#,##0.##").format(value);
    }
}
