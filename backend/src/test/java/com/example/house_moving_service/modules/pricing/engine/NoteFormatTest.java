package com.example.house_moving_service.modules.pricing.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NoteFormatTest {

    @Test
    @DisplayName("Tiền và km theo kiểu Việt Nam: chấm ngăn nghìn, phẩy thập phân, bỏ số 0 thừa")
    void vietnameseFormat() {
        assertEquals("30.000", NoteFormat.money(new BigDecimal("30000")));
        assertEquals("1.050.000", NoteFormat.money(new BigDecimal("1050000.00")));
        assertEquals("150.000", NoteFormat.money(new BigDecimal("150000.00")));
        assertEquals("14", NoteFormat.number(new BigDecimal("14.00")));
        assertEquals("14,3", NoteFormat.number(new BigDecimal("14.30")));
        assertEquals("0,2", NoteFormat.number(new BigDecimal("0.2")));
    }
}
