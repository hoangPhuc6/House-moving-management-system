package com.example.house_moving_service.modules.pricing.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KmRoundingTest {

    @ParameterizedTest(name = "{0} km → {1} km")
    @CsvSource({"14, 14", "14.00, 14", "14.01, 15", "14.3, 15", "14.5, 15", "14.99, 15", "0, 0", "0.2, 1"})
    @DisplayName("Làm tròn lên số nguyên")
    void roundsUp(String km, String expected) {
        assertEquals(new BigDecimal(expected), KmRounding.round(new BigDecimal(km)));
    }
}
