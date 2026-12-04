package com.example.house_moving_service.modules.inventory.dto.request;

import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Bộ lọc danh sách hàng kho (query param), mọi field đều không bắt buộc. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaterialFilterRequest {

    private InventoryItemKind kind;

    private Boolean isActive;

    // Tìm theo một phần tên, không phân biệt hoa thường
    private String keyword;

    // true: tồn < tồn tối thiểu; false: tồn ≥ tồn tối thiểu
    private Boolean lowStock;
}
