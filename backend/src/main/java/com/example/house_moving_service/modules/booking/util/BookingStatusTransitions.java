package com.example.house_moving_service.modules.booking.util;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.example.house_moving_service.modules.booking.enums.BookingStatus.ASSIGNED;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.CANCELLED;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.COMPLETED;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.EXPIRED;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.IN_TRANSIT;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.NEW_PENDING_SURVEY;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.PENDING_PAYMENT_OR_CLAIM;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.PENDING_REVIEW;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.QUOTED_PENDING_SCHEDULE;
import static com.example.house_moving_service.modules.booking.enums.BookingStatus.SURVEYED_PENDING_CONFIRM;

/**
 * Bảng chuyển trạng thái đơn, chỗ duy nhất quy định vòng đời của đơn. Mọi lần đổi trạng thái (của phần đặt đơn hay
 * module khác qua {@code BookingWorkflowService.changeStatus}) phải là một bước có trong bảng.
 *
 * <table>
 *   <caption>Các bước hợp lệ và module gọi</caption>
 *   <tr><th>Từ</th><th>Sang</th><th>Ai gọi</th><th>Ý nghĩa</th></tr>
 *   <tr><td>NEW_PENDING_SURVEY</td><td>SURVEYED_PENDING_CONFIRM</td><td>Báo giá (M5)</td><td>Khảo sát xong, gửi báo giá đầu tiên</td></tr>
 *   <tr><td>PENDING_REVIEW</td><td>SURVEYED_PENDING_CONFIRM</td><td>Đặt đơn (M3)</td><td>Điều phối duyệt đơn thuê xe, hệ thống gửi báo giá</td></tr>
 *   <tr><td>SURVEYED_PENDING_CONFIRM</td><td>QUOTED_PENDING_SCHEDULE</td><td>Thanh toán (M9)</td><td>Admin xác nhận đã nhận cọc</td></tr>
 *   <tr><td>SURVEYED_PENDING_CONFIRM</td><td>EXPIRED</td><td>Báo giá (M5)</td><td>Job: quá hạn báo giá mà chưa cọc</td></tr>
 *   <tr><td>SURVEYED_PENDING_CONFIRM</td><td>NEW_PENDING_SURVEY</td><td>Khảo sát (M4)</td><td>Khảo sát lại trước khi cọc</td></tr>
 *   <tr><td>QUOTED_PENDING_SCHEDULE</td><td>ASSIGNED</td><td>Xếp lịch (M6)</td><td>Đã gán xe và người</td></tr>
 *   <tr><td>ASSIGNED</td><td>QUOTED_PENDING_SCHEDULE</td><td>Xếp lịch (M6)</td><td>Hủy chuyến, đơn chờ xếp lại</td></tr>
 *   <tr><td>ASSIGNED</td><td>IN_TRANSIT</td><td>Vận chuyển (M7)</td><td>Bắt đầu chuyến (phải gán xe, người trước)</td></tr>
 *   <tr><td>IN_TRANSIT</td><td>PENDING_PAYMENT_OR_CLAIM</td><td>Vận chuyển (M7), xếp lịch (M6)</td><td>Giao xong, chờ quyết toán</td></tr>
 *   <tr><td>PENDING_PAYMENT_OR_CLAIM</td><td>COMPLETED</td><td>Thanh toán (M9), kho (M8)</td><td>Thu đủ tiền, vật tư đã trả kho</td></tr>
 *   <tr><td>Mọi trạng thái chưa kết thúc tới hết IN_TRANSIT</td><td>CANCELLED</td><td>Đặt đơn (M3)</td><td>Hủy đơn; ai được hủy ở bước nào do API hủy kiểm</td></tr>
 * </table>
 *
 * <p>COMPLETED, CANCELLED, EXPIRED là trạng thái kết thúc, không chuyển đi đâu nữa.
 */
public final class BookingStatusTransitions {

    private static final Map<BookingStatus, Set<BookingStatus>> NEXT = new EnumMap<>(BookingStatus.class);

    static {
        NEXT.put(NEW_PENDING_SURVEY, EnumSet.of(SURVEYED_PENDING_CONFIRM, CANCELLED));
        NEXT.put(PENDING_REVIEW, EnumSet.of(SURVEYED_PENDING_CONFIRM, CANCELLED));
        NEXT.put(SURVEYED_PENDING_CONFIRM, EnumSet.of(QUOTED_PENDING_SCHEDULE, EXPIRED, NEW_PENDING_SURVEY, CANCELLED));
        NEXT.put(QUOTED_PENDING_SCHEDULE, EnumSet.of(ASSIGNED, CANCELLED));
        NEXT.put(ASSIGNED, EnumSet.of(QUOTED_PENDING_SCHEDULE, IN_TRANSIT, CANCELLED));
        NEXT.put(IN_TRANSIT, EnumSet.of(PENDING_PAYMENT_OR_CLAIM, CANCELLED));
        NEXT.put(PENDING_PAYMENT_OR_CLAIM, EnumSet.of(COMPLETED));
        NEXT.put(COMPLETED, EnumSet.noneOf(BookingStatus.class));
        NEXT.put(CANCELLED, EnumSet.noneOf(BookingStatus.class));
        NEXT.put(EXPIRED, EnumSet.noneOf(BookingStatus.class));
    }

    private BookingStatusTransitions() {
    }

    /** Bước from → to có trong bảng không (from = to không phải là một bước, trả false). */
    public static boolean isAllowed(BookingStatus from, BookingStatus to) {
        return from != null && to != null && NEXT.getOrDefault(from, Set.of()).contains(to);
    }

    /** Các trạng thái đi tiếp được từ from (rỗng nếu là trạng thái kết thúc); không sửa được. */
    public static Set<BookingStatus> nextStatuses(BookingStatus from) {
        Set<BookingStatus> next = from != null ? NEXT.get(from) : null;
        return next == null ? Set.of() : Collections.unmodifiableSet(next);
    }

    /** Trạng thái kết thúc: COMPLETED, CANCELLED, EXPIRED. */
    public static boolean isTerminal(BookingStatus status) {
        return nextStatuses(status).isEmpty();
    }
}
