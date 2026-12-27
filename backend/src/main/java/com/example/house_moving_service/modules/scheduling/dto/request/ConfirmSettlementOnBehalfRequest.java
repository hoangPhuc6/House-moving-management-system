package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Admin xác nhận quyết toán thay khách không vào được ứng dụng. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmSettlementOnBehalfRequest {

    @NotBlank(message = "Vui lòng ghi khách đã đồng ý bằng cách nào")
    @Size(min = 10, max = 500, message = "Lý do từ 10 đến 500 ký tự")
    private String reason;
}
