package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Điều phối từ chối yêu cầu đổi lịch. Khách đọc được lý do. */
public record RejectRescheduleRequest(
        @NotBlank(message = "Vui lòng ghi lý do từ chối")
        @Size(max = 500, message = "Lý do tối đa 500 ký tự")
        String reason) {
}
