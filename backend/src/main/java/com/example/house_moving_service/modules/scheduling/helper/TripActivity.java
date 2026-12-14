package com.example.house_moving_service.modules.scheduling.helper;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Quy ước "chuyến còn giữ xe và người" dùng chung cho mọi truy vấn trùng lịch (schema v4 không có trạng thái chuyến):
 * phân công ASSIGNED, đơn đang ở {@link #ACTIVE_BOOKING_STATUSES} và đội chưa bàn giao ({@link #RELEASED_STAGE}).
 * Đơn hủy / hết hạn / đã bàn giao thì xe và người được trả.
 */
public final class TripActivity {

    /** Đơn đã cọc, đã xếp đội hoặc đang chạy. */
    public static final Set<BookingStatus> ACTIVE_BOOKING_STATUSES = EnumSet.of(
            BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT);

    /** Bước hiện trường mà từ đó xe và người coi như đã rảnh. */
    public static final FieldStage RELEASED_STAGE = FieldStage.HANDED_OVER;

    /** ID chuyến luôn >= 1 nên 0 nghĩa là không loại trừ chuyến nào. */
    public static final int NO_EXCLUDED_SCHEDULE = 0;

    private TripActivity() {
    }

    /** Ngày đầu của khung giờ [start, end) (để so với lịch nghỉ tính theo ngày). */
    public static LocalDate firstDay(LocalDateTime start) {
        return start.toLocalDate();
    }

    /** Ngày cuối của khung giờ [start, end): end là mốc mở nên kết thúc đúng 00:00 thì không tính ngày đó. */
    public static LocalDate lastDay(LocalDateTime end) {
        return end.minusNanos(1).toLocalDate();
    }
}
