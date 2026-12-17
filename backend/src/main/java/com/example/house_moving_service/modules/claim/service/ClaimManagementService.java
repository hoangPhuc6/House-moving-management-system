package com.example.house_moving_service.modules.claim.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.claim.dto.request.ClaimFilterRequest;
import com.example.house_moving_service.modules.claim.dto.request.ProposeClaimRequest;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import org.springframework.data.domain.Pageable;

/**
 * Xử lý khiếu nại phía công ty. Điều phối / Admin: nhận xử lý (OPEN → INVESTIGATING), đề xuất tiền đền
 * (INVESTIGATING → PENDING_APPROVAL), từ chối khiếu nại không hợp lệ (OPEN / INVESTIGATING → REJECTED). Chỉ Admin:
 * duyệt (→ APPROVED, approved_by), trả lại để xác minh thêm (→ INVESTIGATING) hoặc từ chối đề xuất (→ REJECTED).
 * Sai trạng thái → ERR_CLAIM_INVALID_STATUS. Mọi bước ghi booking_audit_logs.
 */
public interface ClaimManagementService {

    PageResponse<ClaimResponse> search(ClaimFilterRequest filter, Pageable pageable);

    ClaimResponse getById(Integer id);

    ClaimResponse startInvestigation(Integer id, Long actorUserId);

    ClaimResponse propose(Integer id, ProposeClaimRequest request, Long actorUserId);

    /** OPEN / INVESTIGATING → REJECTED; note (lý do) bắt buộc. */
    ClaimResponse reject(Integer id, String note, Long actorUserId);

    /** Admin: PENDING_APPROVAL → APPROVED với số tiền đã đề xuất; note không bắt buộc (nối vào handling_note). */
    ClaimResponse approve(Integer id, String note, Long adminUserId);

    /** Admin: PENDING_APPROVAL → INVESTIGATING, xóa số tiền đề xuất; note (lý do trả lại) bắt buộc. */
    ClaimResponse returnToInvestigation(Integer id, String note, Long adminUserId);

    /** Admin: PENDING_APPROVAL → REJECTED; note (lý do) bắt buộc. */
    ClaimResponse rejectProposal(Integer id, String note, Long adminUserId);
}
