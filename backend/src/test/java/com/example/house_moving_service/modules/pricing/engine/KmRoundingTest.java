package com.example.house_moving_service.modules.pricing.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KmRoundingTest {

    @ParameterizedTest(name = "{0} km → {1} km")
    @CsvSource({"14, 14", "14.00, 14", "14.01, 14", "14.3, 14", "14.49, 14", "14.5, 15", "14.99, 15",
            "20.01, 20", "0, 0", "0.2, 0", "0.5, 1"})
    @DisplayName("Làm tròn theo toán học về số nguyên: từ ,5 trở lên thì lên, dưới ,5 thì xuống")
    void roundsHalfUp(String km, String expected) {
        assertEquals(new BigDecimal(expected), KmRounding.round(new BigDecimal(km)));
    }
}
