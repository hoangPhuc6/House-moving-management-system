package com.example.house_moving_service.modules.survey.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Trạng thái một lần khảo sát (booking_surveys.status). Khảo sát lại hoặc sau khi thất bại là một lần khảo sát mới,
 * không có trạng thái riêng.
 */
public enum SurveyStatus {
    /** Đã có lịch hẹn khách chọn (hoặc khảo sát qua ảnh), chưa phân người khảo sát. */
    PENDING,
    /** Điều phối đã phân người khảo sát. */
    ASSIGNED,
    /** Người khảo sát đã nộp kết quả: danh sách đồ, ảnh và báo giá khách đã đồng ý (đặt khi gửi báo giá). */
    SUBMITTED,
    /** Lần khảo sát bị bỏ: đơn hủy, khảo sát thất bại (đã tạo lần mới). */
    CANCELLED;

    // Khảo sát còn đang mở; mỗi đơn tối đa 1
    public static final Set<SurveyStatus> ACTIVE = EnumSet.of(PENDING, ASSIGNED);

    // Đang giữ khung giờ của người khảo sát
    public static final Set<SurveyStatus> OCCUPYING_SLOT = EnumSet.of(ASSIGNED);

    public boolean isActive() {
        return ACTIVE.contains(this);
    }
}
