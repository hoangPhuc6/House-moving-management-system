package com.example.house_moving_service.modules.survey.enums;

/**
 * Hình thức khảo sát (booking_surveys.survey_method): khách chọn lúc đặt đơn, Điều phối đổi được. Điểm đi ngoài bán
 * kính khảo sát tận nơi thì chỉ chọn được PHOTO, VIDEO_CALL.
 */
public enum SurveyMethod {
    /** Khách tự gửi ảnh, người khảo sát lập danh sách đồ; không có khung giờ hẹn. */
    PHOTO,
    /** Gọi video theo lịch hẹn. */
    VIDEO_CALL,
    /** Người khảo sát đến tận nơi theo lịch hẹn. */
    ON_SITE;

    /** Hình thức có ngày và khung giờ hẹn. */
    public boolean hasAppointment() {
        return this != PHOTO;
    }
}
