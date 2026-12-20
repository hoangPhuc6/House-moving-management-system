package com.example.house_moving_service.modules.inventory.mapper;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipLineResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipSummaryResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import org.springframework.stereotype.Component;

import java.util.Comparator;

@Component
public class MaterialSlipMapper {

    public MaterialSlipResponse toResponse(MaterialSlip slip) {
        Booking booking = slip.getBooking();
        return MaterialSlipResponse.builder()
                .id(slip.getId())
                .bookingId(booking != null ? booking.getId() : null)
                .bookingCode(booking != null ? booking.getBookingCode() : null)
                .status(slip.getStatus())
                .note(slip.getNote())
                .createdById(userId(slip.getCreatedBy()))
                .createdAt(slip.getCreatedAt())
                .receivedById(userId(slip.getReceivedBy()))
                .receivedAt(slip.getReceivedAt())
                .returnedById(userId(slip.getReturnedBy()))
                .returnedAt(slip.getReturnedAt())
                .lines(slip.getLines().stream()
                        .sorted(Comparator.comparing((MaterialSlipLine l) -> l.getItem().getId()))
                        .map(this::toLineResponse)
                        .toList())
                .build();
    }

    public MaterialSlipSummaryResponse toSummary(MaterialSlip slip) {
        Booking booking = slip.getBooking();
        return MaterialSlipSummaryResponse.builder()
                .id(slip.getId())
                .bookingId(booking != null ? booking.getId() : null)
                .bookingCode(booking != null ? booking.getBookingCode() : null)
                .status(slip.getStatus())
                .createdAt(slip.getCreatedAt())
                .receivedAt(slip.getReceivedAt())
                .returnedAt(slip.getReturnedAt())
                .build();
    }

    public MaterialSlipLineResponse toLineResponse(MaterialSlipLine line) {
        InventoryItem item = line.getItem();
        return MaterialSlipLineResponse.builder()
                .id(line.getId())
                .inventoryItemId(item.getId())
                .serviceId(item.getService() != null ? item.getService().getId() : null)
                .itemName(item.getName())
                .unit(item.getUnit())
                .kind(item.getKind())
                .issued(line.getIssued())
                .returned(line.getReturned())
                .shortfall(line.getReturned() != null ? line.getIssued() - line.getReturned() : null)
                .currentStock(item.getStock())
                .build();
    }

    // getId của proxy không khởi tạo proxy, không tải User
    private static Long userId(User user) {
        return user != null ? user.getId() : null;
    }
}
