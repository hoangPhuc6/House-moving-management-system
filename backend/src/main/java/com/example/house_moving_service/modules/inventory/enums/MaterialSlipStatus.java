package com.example.house_moving_service.modules.inventory.enums;

/**
 * Trạng thái phiếu vật tư (material_slips.status).
 * <pre>
 * PREPARED ──Leader nhận──► RECEIVED ──Leader khai trả──► RETURN_PENDING ──Admin kiểm nhận──► RETURNED
 *    │
 *    └──hủy đơn──► CANCELLED (hoàn toàn bộ issued về kho)
 * </pre>
 * Trạng thái cuối: RETURNED, CANCELLED.
 */
public enum MaterialSlipStatus {
    PREPARED,
    RECEIVED,
    RETURN_PENDING,
    RETURNED,
    CANCELLED
}
