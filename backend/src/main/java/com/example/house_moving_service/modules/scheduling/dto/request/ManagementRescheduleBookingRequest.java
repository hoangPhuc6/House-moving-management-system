package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Điều phối đổi giờ xe đi của đơn. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ManagementRescheduleBookingRequest {

    @NotNull(message = "Vui lòng chọn ngày giờ mới")
    private LocalDateTime startAt;

    @NotBlank(message = "Vui lòng ghi lý do đổi lịch")
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String reason;
}
