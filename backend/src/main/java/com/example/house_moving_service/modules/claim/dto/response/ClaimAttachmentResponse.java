package com.example.house_moving_service.modules.claim.dto.response;

import com.example.house_moving_service.modules.claim.enums.ClaimFileType;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.LocalDateTime;

/** accessUrl có hạn (app.storage.url-ttl-minutes); null khi chưa cấu hình nơi lưu trữ. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ClaimAttachmentResponse(
        Integer id,
        ClaimFileType fileType,
        String contentType,
        String accessUrl,
        LocalDateTime createdAt
) {
}
