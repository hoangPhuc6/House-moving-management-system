package com.example.house_moving_service.modules.inventory.enums;

/**
 * Loại hàng kho (inventory_items.kind).
 * CONSUMABLE: vật tư bán cho khách (thùng carton, băng keo...), có service_id trỏ tới dịch vụ PACKING.
 * TOOL: dụng cụ (xe đẩy, dây chằng...), phải trả về kho, service_id = null.
 */
public enum InventoryItemKind {
    CONSUMABLE,
    TOOL
}
