package com.example.house_moving_service.modules.survey.enums;

/** Ảnh chụp ở giai đoạn nào (survey_attachments.stage). */
public enum AttachmentStage {
    /** Lúc khảo sát, trước khi báo giá. */
    SURVEY,
    /** Lúc bốc hàng ở điểm đi (đội vận chuyển ghi tình trạng đồ). */
    PICKUP,
    /** Lúc giao xong ở điểm đến. */
    DROPOFF
}
