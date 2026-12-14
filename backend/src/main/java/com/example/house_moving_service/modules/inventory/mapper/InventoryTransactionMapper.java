package com.example.house_moving_service.modules.inventory.mapper;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.inventory.dto.response.InventoryTransactionResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import org.springframework.stereotype.Component;

@Component
public class InventoryTransactionMapper {

    /** Id người thao tác, không tải entity User (getId của proxy không khởi tạo proxy). */
    public static Long actorId(InventoryTransaction tx) {
        if (tx.getCreatedById() != null) {
            return tx.getCreatedById();
        }
        return tx.getCreatedBy() != null ? tx.getCreatedBy().getId() : null;
    }

    /** @param createdByName tên hiển thị người thao tác, service tra theo {@link #actorId} */
    public InventoryTransactionResponse toResponse(InventoryTransaction tx, String createdByName) {
        InventoryItem item = tx.getItem();
        Booking booking = tx.getBooking();
        return InventoryTransactionResponse.builder()
                .id(tx.getId())
                .itemId(item != null ? item.getId() : null)
                .itemName(item != null ? item.getName() : null)
                .kind(item != null ? item.getKind() : null)
                .txnType(tx.getTxnType())
                .delta(tx.getDelta())
                .stockAfter(tx.getStockAfter())
                .bookingId(booking != null ? booking.getId() : null)
                .bookingCode(booking != null ? booking.getBookingCode() : null)
                .slipId(tx.getSlip() != null ? tx.getSlip().getId() : null)
                .note(tx.getNote())
                .createdBy(createdByName)
                .createdAt(tx.getCreatedAt())
                .build();
    }
}
