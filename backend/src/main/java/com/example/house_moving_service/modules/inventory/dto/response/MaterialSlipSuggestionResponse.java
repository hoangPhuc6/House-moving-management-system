package com.example.house_moving_service.modules.inventory.dto.response;

import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Gợi ý dòng phiếu từ báo giá ACCEPTED, không ghi gì. lines: vật tư khớp được hàng kho theo service_id (số lượng làm
 * tròn lên); unmatched: dòng vật tư trên báo giá không có hàng kho tương ứng (ngoài danh mục hoặc dịch vụ chưa gắn hàng).
 */
@Builder
public record MaterialSlipSuggestionResponse(
        Integer bookingId,
        Integer quotationId,
        List<Line> lines,
        List<Unmatched> unmatched
) {

    @Builder
    public record Line(
            Integer inventoryItemId,
            String itemName,
            String unit,
            InventoryItemKind kind,
            int quantity,
            int currentStock,
            boolean active
    ) {
    }

    @Builder
    public record Unmatched(
            Integer serviceId,
            String itemName,
            BigDecimal quantity
    ) {
    }
}
