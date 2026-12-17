package com.example.house_moving_service.modules.booking.util;

import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingCodeGeneratorTest {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private BookingRepository bookingRepository;

    @BeforeEach
    void setUp() {
        bookingRepository = mock(BookingRepository.class);
    }

    private BookingCodeGenerator generatorAt(LocalDateTime vnTime) {
        return new BookingCodeGenerator(bookingRepository, Clock.fixed(vnTime.atZone(VN).toInstant(), VN));
    }

    @ParameterizedTest(name = "({0}, {1}) → {2}")
    @CsvSource({
            "2026, 1, BK-2026-0001",
            "2026, 37, BK-2026-0037",
            "2026, 9999, BK-2026-9999",
            "2026, 10000, BK-2026-10000"
    })
    @DisplayName("Định dạng BK-YYYY-NNNN, tối thiểu 4 chữ số")
    void format(int year, int sequence, String expected) {
        assertThat(BookingCodeGenerator.format(year, sequence)).isEqualTo(expected);
    }

    @Test
    @DisplayName("Chưa có đơn nào trong năm → BK-2026-0001; khóa trước rồi mới đọc số lớn nhất")
    void firstOfYear() {
        when(bookingRepository.findMaxCodeSequence("BK-2026-", 8)).thenReturn(0);

        String code = generatorAt(LocalDateTime.of(2026, 3, 15, 10, 0)).generateUniqueBookingCode();

        assertThat(code).isEqualTo("BK-2026-0001");
        InOrder order = inOrder(bookingRepository);
        order.verify(bookingRepository).lockAdvisory(BookingCodeGenerator.LOCK_KEY);
        order.verify(bookingRepository).findMaxCodeSequence("BK-2026-", 8);
    }

    @Test
    @DisplayName("Đã có BK-2026-0037 → BK-2026-0038")
    void nextAfterMax() {
        when(bookingRepository.findMaxCodeSequence("BK-2026-", 8)).thenReturn(37);

        assertThat(generatorAt(LocalDateTime.of(2026, 11, 30, 9, 0)).generateUniqueBookingCode())
                .isEqualTo("BK-2026-0038");
    }

    @Test
    @DisplayName("Năm theo giờ Việt Nam: 00:30 ngày 01/01/2027 giờ VN (vẫn là 2026 giờ UTC) → đếm lại BK-2027-0001")
    void yearFollowsVietnamTime() {
        when(bookingRepository.findMaxCodeSequence("BK-2027-", 8)).thenReturn(0);

        assertThat(generatorAt(LocalDateTime.of(2027, 1, 1, 0, 30)).generateUniqueBookingCode())
                .isEqualTo("BK-2027-0001");
    }
}
