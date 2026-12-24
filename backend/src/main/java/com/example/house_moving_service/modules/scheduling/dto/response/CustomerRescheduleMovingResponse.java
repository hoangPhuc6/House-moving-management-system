package com.example.house_moving_service.modules.scheduling.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

/**
 * @param teamReleased true = xe hoặc người đã xếp bận ở giờ mới, Điều phối sẽ xếp đội khác
 */
public record CustomerRescheduleMovingResponse(
        Integer bookingId,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime startAt,
        boolean teamReleased
) {
}
