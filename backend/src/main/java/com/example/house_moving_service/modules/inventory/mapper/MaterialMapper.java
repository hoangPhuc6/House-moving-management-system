package com.example.house_moving_service.modules.inventory.mapper;

import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import org.springframework.stereotype.Component;

@Component
public class MaterialMapper {

    public MaterialResponse toResponse(InventoryItem item) {
        Service service = item.getService();
        return MaterialResponse.builder()
                .id(item.getId())
                .name(item.getName())
                .unit(item.getUnit())
                .kind(item.getKind())
                .serviceId(service != null ? service.getId() : null)
                .serviceName(service != null ? service.getName() : null)
                .unitPrice(service != null ? service.getBasePrice() : null)
                .stock(item.getStock())
                .minStock(item.getMinStock())
                .lowStock(item.isLowStock())
                .isActive(item.getIsActive())
                .createdAt(item.getCreatedAt())
                .build();
    }
}
