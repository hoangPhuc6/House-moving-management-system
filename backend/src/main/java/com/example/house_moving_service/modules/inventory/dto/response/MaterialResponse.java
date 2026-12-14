package com.example.house_moving_service.modules.inventory.dto.response;

import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Builder
public record MaterialResponse(
        Integer id,
        String name,
        String unit,
        InventoryItemKind kind,
        Integer serviceId,
        String serviceName,
        // Giá bán lấy từ dịch vụ gắn kèm (chỉ đọc); dụng cụ = null
        BigDecimal unitPrice,
        Integer stock,
        Integer minStock,
        // stock < minStock
        boolean lowStock,
        Boolean isActive,
        LocalDateTime createdAt
) {
}
