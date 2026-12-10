package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Bước hiện trường của chuyến sau khi Leader chuyển bước, kèm trạng thái đơn. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FieldStageResponse {

    private Integer scheduleId;
    private Integer bookingId;
    private FieldStage fieldStage;
    private BookingStatus bookingStatus;
}
