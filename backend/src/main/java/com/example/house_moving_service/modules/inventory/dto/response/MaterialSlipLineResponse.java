package com.example.house_moving_service.modules.inventory.dto.response;

import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import lombok.Builder;

@Builder
public record MaterialSlipLineResponse(
        Integer id,
        Integer inventoryItemId,
        // Dịch vụ bán cho khách của vật tư; null = dụng cụ
        Integer serviceId,
        String itemName,
        String unit,
        InventoryItemKind kind,
        int issued,
        // null = chưa trả
        Integer returned,
        // issued − returned khi đã có số trả: vật tư là số đã dùng, dụng cụ là số hư / mất
        Integer shortfall,
        // Tồn hiện tại của món trong kho
        Integer currentStock
) {
}
