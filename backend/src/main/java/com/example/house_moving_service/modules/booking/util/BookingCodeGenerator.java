package com.example.house_moving_service.modules.booking.util;

import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Cấp mã đơn dạng {@code BK-YYYY-NNNN} (ví dụ {@code BK-2026-0001}): năm theo giờ Việt Nam, số thứ tự tăng dần
 * trong năm, sang năm mới đếm lại từ 0001; quá 9999 đơn / năm thì số dài thêm (BK-2026-10000), cột 30 ký tự vẫn đủ.
 *
 * <p>Phải gọi trong transaction đặt đơn: khóa tư vấn giữ đến khi transaction đó kết thúc nên hai khách đặt cùng lúc
 * không lấy trùng số; đơn đặt lỗi (rollback) thì số đó được dùng lại cho đơn sau.
 */
@Component
@RequiredArgsConstructor
public class BookingCodeGenerator {

    public static final String PREFIX = "BK-";
    // Khóa số riêng cho việc cấp mã đơn (chữ "BKCODE" theo mã ASCII), không trùng khóa tư vấn nơi khác
    static final long LOCK_KEY = 0x424B434F4445L;

    private final BookingRepository bookingRepository;
    private final Clock clock;

    /** Prefix của năm, ví dụ "BK-2026-". */
    public static String yearPrefix(int year) {
        return PREFIX + year + "-";
    }

    /** Ghép mã từ năm và số thứ tự, tối thiểu 4 chữ số: (2026, 7) → "BK-2026-0007". */
    public static String format(int year, int sequence) {
        return yearPrefix(year) + String.format("%04d", sequence);
    }

    /** Mã đơn kế tiếp của năm hiện tại. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String generateUniqueBookingCode() {
        int year = LocalDate.now(clock).getYear();
        String prefix = yearPrefix(year);
        bookingRepository.lockAdvisory(LOCK_KEY);
        int next = bookingRepository.findMaxCodeSequence(prefix, prefix.length()) + 1;
        return format(year, next);
    }
}
