package com.example.house_moving_service.modules.survey.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Giờ khách chọn có xếp được xe và người không, theo số đang đề xuất.
 *
 * @param desiredStartAt giờ đi hiện tại của đơn
 * @param shortages      những gì thiếu ở giờ hiện tại, rỗng = đủ
 * @param date           ngày đang xem giờ trống
 * @param freeStartTimes các giờ đi chẵn trong ngày đó còn đủ xe và người
 */
public record SurveySlotCheckResponse(
        Integer bookingId,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime desiredStartAt,
        List<String> shortages,
        LocalDate date,
        @JsonFormat(pattern = "HH:mm") List<LocalTime> freeStartTimes
) {
}
