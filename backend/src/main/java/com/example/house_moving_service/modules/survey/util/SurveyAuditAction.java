package com.example.house_moving_service.modules.survey.util;

/**
 * Mã thao tác của phần khảo sát ghi vào nhật ký đơn (booking_audit_logs.action). Bảng booking_surveys không có cột
 * ghi chú, nên lịch sử phân người, đổi lịch, hủy, thất bại... ghi ở nhật ký đơn.
 */
public final class SurveyAuditAction {

    /** Tạo lần khảo sát có kèm ghi chú. */
    public static final String SURVEY_CREATED = "SURVEY_CREATED";
    /** Điều phối phân (hoặc đổi) người khảo sát. */
    public static final String SURVEYOR_ASSIGNED = "SURVEYOR_ASSIGNED";
    /** Điều phối gỡ người khảo sát, lần khảo sát về chờ phân. */
    public static final String SURVEYOR_UNASSIGNED = "SURVEYOR_UNASSIGNED";
    /** Đổi ngày, khung giờ, hình thức khảo sát. */
    public static final String SURVEY_RESCHEDULED = "SURVEY_RESCHEDULED";
    /** Hủy lần khảo sát (Điều phối hủy, hoặc đơn bị hủy). */
    public static final String SURVEY_CANCELLED = "SURVEY_CANCELLED";
    /** Khảo sát thất bại. */
    public static final String SURVEY_FAILED = "SURVEY_FAILED";
    /** Mở lần khảo sát mới thay lần đã nộp. */
    public static final String SURVEY_RESURVEY = "SURVEY_RESURVEY";
    /** Chốt kết quả khảo sát khi phần báo giá gửi báo giá (SurveySubmissionService.markSubmitted). */
    public static final String SURVEY_SUBMITTED = "SURVEY_SUBMITTED";

    private SurveyAuditAction() {
    }
}
