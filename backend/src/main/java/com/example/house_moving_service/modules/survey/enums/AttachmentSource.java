package com.example.house_moving_service.modules.survey.enums;

/** Ai tải ảnh lên (survey_attachments.source). */
public enum AttachmentSource {
    /** Khách tự tải. */
    CUSTOMER,
    /** Người khảo sát tải (chụp tận nơi, hoặc lưu lại ảnh khách gửi qua kênh khác). */
    SURVEYOR,
    /** Đội vận chuyển / Leader tải khi chạy chuyến. */
    CREW
}
