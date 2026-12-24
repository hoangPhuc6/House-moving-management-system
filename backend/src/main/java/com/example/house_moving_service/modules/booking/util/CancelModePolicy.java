package com.example.house_moving_service.modules.booking.util;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.booking.enums.CancelMode;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Quy tắc hủy đơn: ai hủy được ở trạng thái nào và loại hủy (cancel_mode) để phần thanh toán hoàn / giữ cọc.
 * Hàm thuần, không đọc DB; thời điểm hiện tại và mốc giờ do người gọi truyền vào.
 *
 * <p>Đã cọc hay chưa suy từ trạng thái, không hỏi phần thanh toán: đơn chỉ sang QUOTED_PENDING_SCHEDULE khi cọc đã
 * được xác nhận, nên QUOTED_PENDING_SCHEDULE, ASSIGNED, IN_TRANSIT là đã cọc.
 */
public final class CancelModePolicy {

    /** Trạng thái khách tự hủy được: từ lúc đặt tới trước khi xe chạy (IN_TRANSIT). */
    public static final Set<BookingStatus> CUSTOMER_CANCELLABLE = EnumSet.of(
            BookingStatus.NEW_PENDING_SURVEY,
            BookingStatus.PENDING_REVIEW,
            BookingStatus.SURVEYED_PENDING_CONFIRM,
            BookingStatus.QUOTED_PENDING_SCHEDULE,
            BookingStatus.ASSIGNED);

    /** Trạng thái Điều phối / Admin hủy được: tới hết khi xe đang chạy (IN_TRANSIT). */
    public static final Set<BookingStatus> MANAGEMENT_CANCELLABLE = EnumSet.of(
            BookingStatus.NEW_PENDING_SURVEY,
            BookingStatus.PENDING_REVIEW,
            BookingStatus.SURVEYED_PENDING_CONFIRM,
            BookingStatus.QUOTED_PENDING_SCHEDULE,
            BookingStatus.ASSIGNED,
            BookingStatus.IN_TRANSIT);

    /** Trạng thái đã cọc. */
    public static final Set<BookingStatus> DEPOSIT_PAID = EnumSet.of(
            BookingStatus.QUOTED_PENDING_SCHEDULE,
            BookingStatus.ASSIGNED,
            BookingStatus.IN_TRANSIT);

    private CancelModePolicy() {
    }

    /**
     * Loại hủy khi khách hủy (hoặc hủy theo yêu cầu khách).
     * <ul>
     *   <li>Chưa cọc → null (hủy miễn phí, không có gì để hoàn).</li>
     *   <li>Đã cọc, còn ít nhất {@code lockHours} giờ trước giờ đi → REFUND_FULL.</li>
     *   <li>Đã cọc, còn dưới {@code lockHours} giờ (kể cả đã quá giờ đi) → FORFEIT.</li>
     * </ul>
     *
     * @param startAt   giờ đi của đơn
     * @param now       bây giờ (giờ Việt Nam)
     * @param lockHours pricing_settings.reschedule_lock_hours
     */
    public static CancelMode forCustomer(BookingStatus status, LocalDateTime startAt, LocalDateTime now, int lockHours) {
        if (!DEPOSIT_PAID.contains(status)) {
            return null;
        }
        boolean earlyEnough = startAt != null && !now.plusHours(lockHours).isAfter(startAt);
        return earlyEnough ? CancelMode.REFUND_FULL : CancelMode.FORFEIT;
    }

    /**
     * Loại hủy khi Điều phối / Admin hủy, theo nguyên nhân. Chưa cọc → null với mọi nguyên nhân.
     * <ul>
     *   <li>Theo yêu cầu khách → như {@link #forCustomer}.</li>
     *   <li>Khách khai sai, không đồng ý giá mới → REFUND_PARTIAL (phần thanh toán giữ lại theo
     *       customer_fault_forfeit_percent).</li>
     *   <li>Công ty hủy → REFUND_FULL.</li>
     * </ul>
     */
    public static CancelMode forManagement(CancelCause cause, BookingStatus status, LocalDateTime startAt,
            LocalDateTime now, int lockHours) {
        if (!DEPOSIT_PAID.contains(status)) {
            return null;
        }
        return switch (cause != null ? cause : CancelCause.CUSTOMER_REQUEST) {
            case CUSTOMER_REQUEST -> forCustomer(status, startAt, now, lockHours);
            case CUSTOMER_FAULT -> CancelMode.REFUND_PARTIAL;
            case COMPANY -> CancelMode.REFUND_FULL;
        };
    }

    /** Diễn giải nguyên nhân cho nhật ký đơn. */
    public static String describeCause(CancelCause cause) {
        return switch (cause != null ? cause : CancelCause.CUSTOMER_REQUEST) {
            case CUSTOMER_REQUEST -> "theo yêu cầu khách";
            case CUSTOMER_FAULT -> "khách khai sai, không đồng ý giá mới";
            case COMPANY -> "công ty hủy";
        };
    }

    /** Diễn giải loại hủy cho nhật ký đơn. */
    public static String describe(CancelMode mode) {
        if (mode == null) {
            return "chưa cọc, hủy miễn phí";
        }
        return switch (mode) {
            case REFUND_FULL -> "hoàn toàn bộ cọc";
            case REFUND_PARTIAL -> "hoàn một phần cọc";
            case FORFEIT -> "mất cọc (hủy sát giờ đi)";
            case HOLD -> "bảo lưu cọc 3 tháng cho đơn sau (hủy sát giờ đi)";
        };
    }
}
