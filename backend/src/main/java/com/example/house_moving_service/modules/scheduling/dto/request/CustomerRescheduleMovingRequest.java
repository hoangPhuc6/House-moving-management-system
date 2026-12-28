package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Khách xin dời giờ xe bắt đầu đi. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CustomerRescheduleMovingRequest {

    @NotNull(message = "Vui lòng chọn ngày giờ mới")
    private LocalDateTime startAt;

    // Không bắt buộc
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String reason;
}
