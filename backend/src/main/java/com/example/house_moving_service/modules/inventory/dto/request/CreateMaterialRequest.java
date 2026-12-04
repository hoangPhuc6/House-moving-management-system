package com.example.house_moving_service.modules.inventory.dto.request;

import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Admin thêm hàng vào kho. Tồn ban đầu luôn = 0; muốn có hàng phải nhập kho. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateMaterialRequest {

    @NotBlank(message = "Tên hàng không được để trống")
    @Size(max = 255, message = "Tên hàng tối đa 255 ký tự")
    private String name;

    @NotBlank(message = "Đơn vị tính không được để trống")
    @Size(max = 50, message = "Đơn vị tính tối đa 50 ký tự")
    private String unit;

    // CONSUMABLE / TOOL; không sửa được sau khi tạo
    @NotNull(message = "Loại hàng không được để trống")
    private InventoryItemKind kind;

    // CONSUMABLE: bắt buộc, dịch vụ chưa gắn với hàng nào khác. TOOL: phải để trống
    private Integer serviceId;

    // Không truyền thì 0 (không cảnh báo tồn thấp)
    @Min(value = 0, message = "Tồn tối thiểu không được âm")
    private Integer minStock;
}
