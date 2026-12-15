package com.example.house_moving_service.modules.claim.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Trạng thái khiếu nại: OPEN (khách vừa gửi) → INVESTIGATING (Điều phối đang xác minh) → PENDING_APPROVAL (đã đề xuất
 * số tiền đền, chờ Admin) → APPROVED / REJECTED. Admin trả lại thì PENDING_APPROVAL → INVESTIGATING.
 */
public enum ClaimStatus {
    OPEN,
    INVESTIGATING,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED;

    /** Chưa có kết quả: mỗi đơn chỉ được có một khiếu nại ở các trạng thái này. */
    public static final Set<ClaimStatus> UNRESOLVED = EnumSet.of(OPEN, INVESTIGATING, PENDING_APPROVAL);

    public boolean isResolved() {
        return this == APPROVED || this == REJECTED;
    }
}
