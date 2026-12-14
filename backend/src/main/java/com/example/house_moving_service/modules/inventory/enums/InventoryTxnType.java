package com.example.house_moving_service.modules.inventory.enums;

/**
 * Loại giao dịch kho (inventory_transactions.txn_type) và ràng buộc của từng loại:
 * <pre>
 * IN      delta &gt; 0  slip_id null   note tùy
 * OUT     delta &lt; 0  slip_id có      note tùy        (xuất theo phiếu)
 * OUT     delta &lt; 0  slip_id null    note bắt buộc   (hủy hàng hư trong kho)
 * RETURN  delta &gt; 0  slip_id có      note tùy
 * ADJUST  delta ≠ 0  slip_id null    note bắt buộc   (kiểm kê: tồn kiểm − tồn cũ)
 * </pre>
 */
public enum InventoryTxnType {
    IN,
    OUT,
    RETURN,
    ADJUST;

    /** delta có đúng dấu với loại giao dịch không. */
    public boolean allowsDelta(int delta) {
        return switch (this) {
            case IN, RETURN -> delta > 0;
            case OUT -> delta < 0;
            case ADJUST -> delta != 0;
        };
    }

    /** Có / không gắn phiếu vật tư có hợp lệ với loại giao dịch không. */
    public boolean allowsSlip(boolean hasSlip) {
        return switch (this) {
            case IN, ADJUST -> !hasSlip;
            case RETURN -> hasSlip;
            case OUT -> true;
        };
    }

    /** Bắt buộc ghi lý do: ADJUST, và OUT không theo phiếu (hủy hàng hư trong kho). */
    public boolean requiresNote(boolean hasSlip) {
        return this == ADJUST || (this == OUT && !hasSlip);
    }
}
