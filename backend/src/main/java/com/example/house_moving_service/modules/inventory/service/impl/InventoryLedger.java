package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.InventoryTransactionRepository;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Nơi DUY NHẤT đổi inventory_items.stock. Mỗi lần đổi: khóa dòng hàng kho, kiểm tồn sau giao dịch ≥ 0, cập nhật tồn
 * và ghi đúng một dòng inventory_transactions kèm stock_after. Chỉ dùng nội bộ module inventory.
 * <p>
 * Phải chạy trong transaction của service gọi (MANDATORY) để khóa giữ đến lúc commit và lỗi thì rollback cả request.
 * Thứ tự khóa của M8: phiếu (material_slips FOR UPDATE) → hàng kho theo id tăng dần.
 * booking của giao dịch theo phiếu lấy từ phiếu (service gọi truyền booking của phiếu), không nhận từ request.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryLedger {

    private final InventoryItemRepository itemRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final MaterialSlipRepository slipRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final UserLookupService userLookupService;
    private final Clock clock;

    /**
     * Một lần đổi tồn kho.
     *
     * @param delta     thay đổi tồn có dấu, phải khớp loại: IN / RETURN &gt; 0, OUT &lt; 0, ADJUST ≠ 0
     * @param bookingId đơn của phiếu; chỉ truyền cùng slipId
     * @param slipId    bắt buộc với RETURN; có với OUT theo phiếu; null với IN, ADJUST, OUT hủy hàng hư trong kho
     * @param note      bắt buộc với ADJUST và OUT không theo phiếu
     */
    @Builder
    public record Entry(
            Integer itemId,
            InventoryTxnType type,
            int delta,
            Integer bookingId,
            Integer slipId,
            String note,
            Long actorUserId
    ) {
    }

    /** Khóa dòng hàng kho (SELECT ... FOR UPDATE); không có thì ERR_MATERIAL_NOT_FOUND. */
    @Transactional(propagation = Propagation.MANDATORY)
    public InventoryItem lockItem(Integer itemId) {
        if (itemId == null) {
            throw new AppException(ErrorCode.ERR_MATERIAL_NOT_FOUND, (Object) null);
        }
        return itemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MATERIAL_NOT_FOUND, itemId));
    }

    /**
     * Kiểm trước khi ghi sổ (hàng đã khóa): tồn hiện tại đủ để lấy ra {@code qty} không. Service xử lý nhiều món gọi
     * hàm này cho mọi món trước khi ghi giao dịch nào, để thiếu tồn một món thì không ghi gì.
     */
    public void requireAvailable(InventoryItem item, int qty) {
        if (item.getStock() < qty) {
            throw insufficient(item, qty);
        }
    }

    /** Ghi một giao dịch và cập nhật tồn; trả dòng giao dịch đã lưu. Không hợp lệ hoặc thiếu tồn thì không đổi gì. */
    @Transactional(propagation = Propagation.MANDATORY)
    public InventoryTransaction post(Entry entry) {
        String note = trimToNull(entry != null ? entry.note() : null);
        validate(entry, note);
        InventoryItem item = lockItem(entry.itemId());

        int stockAfter;
        try {
            stockAfter = Math.addExact(item.getStock(), entry.delta());
        } catch (ArithmeticException ex) {
            throw new AppException(ErrorCode.ERR_INVENTORY_INVALID_QUANTITY, "tồn kho vượt giới hạn cho phép");
        }
        if (stockAfter < 0) {
            throw insufficient(item, -entry.delta());
        }

        item.setStock(stockAfter);
        itemRepository.save(item);

        InventoryTransaction transaction = InventoryTransaction.builder()
                .item(item)
                .txnType(entry.type())
                .delta(entry.delta())
                .stockAfter(stockAfter)
                .booking(entry.bookingId() != null ? bookingWorkflowService.getReference(entry.bookingId()) : null)
                .slip(entry.slipId() != null ? slipRepository.getReferenceById(entry.slipId()) : null)
                .note(note)
                .createdBy(entry.actorUserId() != null ? userLookupService.getUserReference(entry.actorUserId()) : null)
                .createdAt(LocalDateTime.now(clock))
                .build();
        InventoryTransaction saved = transactionRepository.save(transaction);

        log.info("Inventory itemId={} type={} delta={} stockAfter={} slipId={} (bookingId={}, actor={})",
                item.getId(), entry.type(), entry.delta(), stockAfter, entry.slipId(), entry.bookingId(),
                entry.actorUserId());
        return saved;
    }

    private static AppException insufficient(InventoryItem item, int requested) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("itemId", item.getId());
        details.put("stock", item.getStock());
        details.put("requested", requested);
        return AppException.withDetails(ErrorCode.ERR_INVENTORY_INSUFFICIENT, details,
                item.getName() + " (còn " + item.getStock() + ", cần " + requested + ")");
    }

    // Ràng buộc theo loại giao dịch (dấu delta, slip_id, note); sai thì ERR_INVENTORY_INVALID_QUANTITY
    private static void validate(Entry entry, String note) {
        if (entry == null || entry.type() == null) {
            throw new IllegalArgumentException("Thiếu loại giao dịch kho");
        }
        InventoryTxnType type = entry.type();
        boolean hasSlip = entry.slipId() != null;
        if (!type.allowsDelta(entry.delta())) {
            throw new AppException(ErrorCode.ERR_INVENTORY_INVALID_QUANTITY,
                    "delta " + entry.delta() + " không hợp lệ với giao dịch " + type);
        }
        if (!type.allowsSlip(hasSlip)) {
            throw new AppException(ErrorCode.ERR_INVENTORY_INVALID_QUANTITY,
                    hasSlip ? "giao dịch " + type + " không được gắn phiếu vật tư"
                            : "giao dịch " + type + " bắt buộc gắn phiếu vật tư");
        }
        // Đơn chỉ đi kèm phiếu: booking của giao dịch luôn lấy từ phiếu
        if (hasSlip != (entry.bookingId() != null)) {
            throw new AppException(ErrorCode.ERR_INVENTORY_INVALID_QUANTITY,
                    "đơn hàng của giao dịch phải lấy từ phiếu vật tư");
        }
        if (type.requiresNote(hasSlip) && note == null) {
            throw new AppException(ErrorCode.ERR_INVENTORY_INVALID_QUANTITY,
                    "giao dịch " + type + (hasSlip ? "" : " không theo phiếu") + " bắt buộc ghi lý do");
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
