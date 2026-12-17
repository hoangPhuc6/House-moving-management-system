package com.example.house_moving_service.modules.inventory.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Một món trong phiếu nhập kho. quantity ≤ 0 do service báo ERR_INVENTORY_INVALID_QUANTITY. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ImportInventoryItemRequest {

    @NotNull(message = "Hàng kho không được để trống")
    private Integer inventoryItemId;

    @NotNull(message = "Số lượng không được để trống")
    private Integer quantity;
}
