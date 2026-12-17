package com.example.house_moving_service.modules.inventory.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/** Leader khai trả: phải có đủ mọi dòng của phiếu. note là biên bản khi hư / mất dụng cụ. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReturnMaterialSlipRequest {

    @NotEmpty(message = "Danh sách dòng trả không được để trống")
    private List<@Valid MaterialSlipReturnLineRequest> lines;

    @Size(max = 5000, message = "Ghi chú tối đa 5000 ký tự")
    private String note;
}
