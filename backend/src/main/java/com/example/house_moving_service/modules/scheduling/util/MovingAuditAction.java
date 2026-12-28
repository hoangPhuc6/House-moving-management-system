package com.example.house_moving_service.modules.scheduling.util;

/**
 * Mã thao tác của phần vận chuyển ghi vào booking_audit_logs.action (cùng kiểu BookingAuditAction của phần đặt đơn).
 */
public final class MovingAuditAction {

    /** Leader bắt đầu đồng hồ chờ khách. */
    public static final String WAIT_STARTED = "WAIT_STARTED";
    /** Leader dừng đồng hồ chờ khách, phí chờ được tính lại theo tổng số phút. */
    public static final String WAIT_STOPPED = "WAIT_STOPPED";
    /** Leader gửi quyết toán sau khi giao (dấu vết để khách xác nhận được). */
    public static final String SETTLEMENT_SENT = "SETTLEMENT_SENT";
    /** Khách xác nhận quyết toán: bàn giao xong, bắt đầu tính hạn khiếu nại. */
    public static final String SETTLEMENT_CONFIRMED = "SETTLEMENT_CONFIRMED";
    /** Điều phối lập lịch chuyến cho đơn. */
    public static final String SCHEDULE_CREATED = "SCHEDULE_CREATED";
    /** Điều phối đổi giờ chuyến. */
    public static final String SCHEDULE_RESCHEDULED = "SCHEDULE_RESCHEDULED";
    /** Khách xin đổi giờ chuyển hoặc lịch khảo sát, chờ Điều phối duyệt. */
    public static final String RESCHEDULE_REQUESTED = "RESCHEDULE_REQUESTED";
    /** Khách rút yêu cầu đổi lịch. */
    public static final String RESCHEDULE_WITHDRAWN = "RESCHEDULE_WITHDRAWN";
    /** Điều phối từ chối yêu cầu đổi lịch, lịch cũ giữ nguyên. */
    public static final String RESCHEDULE_REJECTED = "RESCHEDULE_REJECTED";
    /** Điều phối thay đổi xe hoặc người của chuyến (chưa đổi trạng thái đơn). */
    public static final String TEAM_CHANGED = "TEAM_CHANGED";
    /** Đã xếp đủ xe và người theo báo giá: đơn QUOTED_PENDING_SCHEDULE → ASSIGNED. */
    public static final String TEAM_ASSIGNED = "TEAM_ASSIGNED";
    /** Đội không còn đủ (bỏ bớt xe / người): đơn ASSIGNED → QUOTED_PENDING_SCHEDULE. */
    public static final String TEAM_INCOMPLETE = "TEAM_INCOMPLETE";
    /** Nhân viên báo sự cố xe. */
    public static final String VEHICLE_INCIDENT_REPORTED = "VEHICLE_INCIDENT_REPORTED";
    /** Điều phối xử lý sự cố xe (thay xe / tài xế, cho xe nghỉ sửa). */
    public static final String VEHICLE_INCIDENT_RESOLVED = "VEHICLE_INCIDENT_RESOLVED";
    /** Tiền tố nhật ký Leader chuyển bước hiện trường, ví dụ FIELD_STAGE:MOVING. */
    public static final String FIELD_STAGE_PREFIX = "FIELD_STAGE:";

    private MovingAuditAction() {
    }
}
