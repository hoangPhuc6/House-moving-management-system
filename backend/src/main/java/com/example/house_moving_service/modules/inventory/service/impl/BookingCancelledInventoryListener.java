package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Đơn bị hủy thì xử lý phiếu vật tư của đơn, trong transaction hủy đơn (người thao tác là người hủy đơn):
 * <pre>
 * Không có phiếu              → không làm gì
 * PREPARED                    → RETURN +issued từng dòng (hàng còn ở kho, chưa giao Leader), phiếu → CANCELLED
 * RECEIVED / RETURN_PENDING   → không tự hoàn kho (hàng đang ở chỗ Leader), giữ phiếu để đi tiếp luồng trả hàng,
 *                               log.warn để Admin thu hồi
 * RETURNED / CANCELLED        → không làm gì
 * </pre>
 * Thứ tự khóa: phiếu (FOR UPDATE) → hàng kho theo id tăng dần (InventoryLedger khóa từng món khi ghi sổ).
 * Khóa phiếu xong mới kiểm trạng thái: Leader có thể vừa bấm nhận hàng đúng lúc đơn bị hủy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingCancelledInventoryListener {

    private final MaterialSlipRepository slipRepository;
    private final InventoryLedger inventoryLedger;

    @EventListener
    @Transactional(rollbackFor = Exception.class)
    public void onBookingCancelled(BookingCancelledEvent event) {
        Optional<MaterialSlip> locked = slipRepository.findByBookingIdForUpdate(event.bookingId());
        if (locked.isEmpty()) {
            return;
        }
        MaterialSlip slip = locked.get();

        switch (slip.getStatus()) {
            case PREPARED -> returnAndCancel(slip, event);
            case RECEIVED, RETURN_PENDING -> log.warn("Booking id: {} cancelled while material slip id: {} is {}, "
                            + "materials are with the leader and must be collected back (slip kept)",
                    event.bookingId(), slip.getId(), slip.getStatus());
            case RETURNED, CANCELLED -> {
                // Trạng thái cuối, không còn gì để hoàn
            }
        }
    }

    private void returnAndCancel(MaterialSlip slip, BookingCancelledEvent event) {
        String note = event.reason() != null && !event.reason().isBlank()
                ? "Hủy đơn: " + event.reason().trim()
                : "Hủy đơn";
        // booking của giao dịch lấy từ phiếu, không lấy từ sự kiện
        Integer bookingId = slip.getBooking().getId();

        List<MaterialSlipLine> lines = slip.getLines().stream()
                .sorted(Comparator.comparing((MaterialSlipLine line) -> line.getItem().getId())
                        .thenComparing(MaterialSlipLine::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        for (MaterialSlipLine line : lines) {
            if (line.getIssued() <= 0) {
                continue;
            }
            inventoryLedger.post(InventoryLedger.Entry.builder()
                    .itemId(line.getItem().getId())
                    .type(InventoryTxnType.RETURN)
                    .delta(line.getIssued())
                    .bookingId(bookingId)
                    .slipId(slip.getId())
                    .note(note)
                    .actorUserId(event.actorUserId())
                    .build());
        }

        slip.setStatus(MaterialSlipStatus.CANCELLED);
        slipRepository.save(slip);
        log.info("Material slip id: {} of booking id: {} PREPARED -> CANCELLED, {} line(s) returned to stock",
                slip.getId(), bookingId, lines.size());
    }
}
