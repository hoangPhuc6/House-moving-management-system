package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Chuyến cho khách: bước hiện trường, giờ hẹn / thực tế, biển số xe, liên hệ Leader. Không gồm nhật ký và id nhân viên. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CustomerMovingTripResponse(
        Integer id,
        FieldStage fieldStage,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        LocalDateTime actualStartAt,
        LocalDateTime actualEndAt,
        Long delayMinutes,
        Integer waitingMinutes,
        BigDecimal waitFee,
        LocalDateTime handoverConfirmedAt,
        List<String> licensePlates,
        LeaderContact leader,
        // false: đơn không lấy gì ở kho, bỏ bước nhận vật tư
        Boolean materialsRequired
) {
}
