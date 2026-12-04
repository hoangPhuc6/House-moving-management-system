package com.example.house_moving_service.modules.inventory.dto.response;

import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record InventoryTransactionResponse(
        Integer id,
        Integer itemId,
        String itemName,
        InventoryItemKind kind,
        InventoryTxnType txnType,
        // Thay đổi tồn có dấu: IN / RETURN dương, OUT âm, ADJUST = tồn kiểm − tồn cũ
        Integer delta,
        // Tồn sau giao dịch
        Integer stockAfter,
        Integer bookingId,
        String bookingCode,
        Integer slipId,
        String note,
        // Tên người thao tác
        String createdBy,
        LocalDateTime createdAt
) {
}
