package com.example.house_moving_service.modules.survey.enums;

/** Bộ lọc nhanh danh sách khảo sát của Điều phối; mỗi bộ lọc có thứ tự sắp riêng khi không truyền sort. */
public enum SurveyQueue {
    /** "Có ảnh, chưa phân người": khảo sát qua ảnh, PENDING, khách đã gửi ít nhất 1 ảnh. Cũ nhất lên đầu. */
    PHOTO_READY,
    /** "Đã phân, chưa nộp": mọi hình thức, ASSIGNED. Phân lâu nhất (assigned_at) lên đầu. */
    ASSIGNED_NOT_SUBMITTED,
    /** "Chờ ảnh": khảo sát qua ảnh chưa nộp (PENDING / ASSIGNED). Chờ lâu nhất (tính từ lúc đặt đơn) lên đầu. */
    WAITING_PHOTOS
}
