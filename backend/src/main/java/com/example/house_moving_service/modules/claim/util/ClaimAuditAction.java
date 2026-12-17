package com.example.house_moving_service.modules.claim.util;

/** Mã thao tác khiếu nại ghi vào booking_audit_logs. */
public final class ClaimAuditAction {

    public static final String CLAIM_CREATED = "CLAIM_CREATED";
    public static final String CLAIM_EVIDENCE_ADDED = "CLAIM_EVIDENCE_ADDED";
    public static final String CLAIM_INVESTIGATING = "CLAIM_INVESTIGATING";
    public static final String CLAIM_PROPOSED = "CLAIM_PROPOSED";
    public static final String CLAIM_RETURNED = "CLAIM_RETURNED";
    public static final String CLAIM_APPROVED = "CLAIM_APPROVED";
    public static final String CLAIM_REJECTED = "CLAIM_REJECTED";

    private ClaimAuditAction() {
    }
}
