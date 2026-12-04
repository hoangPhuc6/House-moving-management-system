package com.example.house_moving_service.modules.inventory.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Hủy hàng hư ngay trong kho: ghi OUT không gắn phiếu, trừ tồn. quantity ≤ 0 do service báo
 * ERR_INVENTORY_INVALID_QUANTITY.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DamageInventoryRequest {

    @NotNull(message = "Hàng kho không được để trống")
    private Integer inventoryItemId;

    @NotNull(message = "Số lượng không được để trống")
    private Integer quantity;

    @NotBlank(message = "Lý do xuất hủy không được để trống")
    @Size(max = 5000, message = "Lý do tối đa 5000 ký tự")
    private String note;
}
