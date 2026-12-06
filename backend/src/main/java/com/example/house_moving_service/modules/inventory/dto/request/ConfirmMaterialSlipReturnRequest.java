package com.example.house_moving_service.modules.inventory.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Admin kiểm nhận. Không gửi lines thì nhập kho theo số Leader đã khai; gửi lines thì là số Admin đếm lại (phải đủ mọi
 * dòng). note là biên bản, ghi đè biên bản Leader nếu có gửi.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfirmMaterialSlipReturnRequest {

    private List<@Valid MaterialSlipReturnLineRequest> lines;

    @Size(max = 5000, message = "Ghi chú tối đa 5000 ký tự")
    private String note;
}
