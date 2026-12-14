package com.example.house_moving_service.modules.inventory.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Admin sửa hàng kho (ghi đè toàn bộ các field dưới đây). Không có kind, stock: truyền lên cũng bị bỏ qua.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateMaterialRequest {

    @NotBlank(message = "Tên hàng không được để trống")
    @Size(max = 255, message = "Tên hàng tối đa 255 ký tự")
    private String name;

    @NotBlank(message = "Đơn vị tính không được để trống")
    @Size(max = 50, message = "Đơn vị tính tối đa 50 ký tự")
    private String unit;

    @NotNull(message = "Tồn tối thiểu không được để trống")
    @Min(value = 0, message = "Tồn tối thiểu không được âm")
    private Integer minStock;

    // CONSUMABLE: bắt buộc, dịch vụ chưa gắn với hàng nào khác. TOOL: phải để trống
    private Integer serviceId;
}
