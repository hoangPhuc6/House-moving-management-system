package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;

/** Một dòng trong danh sách chuyến của điều phối: chỉ tính phân công còn hiệu lực. */
@Builder
public record MovingScheduleSummaryResponse(
        Integer id,
        Integer bookingId,
        String bookingCode,
        BookingStatus bookingStatus,
        FieldStage fieldStage,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        LocalDateTime actualStartAt,
        LocalDateTime actualEndAt,
        String leaderName,
        int staffCount,
        List<String> licensePlates
) {
}
