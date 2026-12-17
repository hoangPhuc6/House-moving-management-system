package com.example.house_moving_service.modules.survey.dto.request;

import com.example.house_moving_service.modules.survey.enums.PhotoCategory;

/**
 * Thông tin kèm theo khi tải ảnh / video khảo sát (các field multipart ngoài file).
 *
 * @param category     ảnh chụp cái gì; null → OTHER
 * @param subject      mô tả ngắn, ví dụ "Thang bộ - điểm đi" (tối đa 255 ký tự); null / rỗng → không có
 * @param surveyItemId món đồ của lần khảo sát này mà ảnh chụp; null → ảnh chung
 */
public record AttachmentUploadInfo(PhotoCategory category, String subject, Integer surveyItemId) {

    public static final AttachmentUploadInfo NONE = new AttachmentUploadInfo(null, null, null);
}
