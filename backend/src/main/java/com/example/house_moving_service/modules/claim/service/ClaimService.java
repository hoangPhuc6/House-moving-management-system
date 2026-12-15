package com.example.house_moving_service.modules.claim.service;

import com.example.house_moving_service.modules.claim.dto.response.ClaimEligibilityResponse;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Khách khiếu nại hư hỏng / mất đồ của đơn mình. Mọi hàm: đơn không tồn tại → ERR_BOOKING_NOT_FOUND, không phải chủ đơn
 * → ERR_BOOKING_FORBIDDEN.
 */
public interface ClaimService {

    /** Đơn có khiếu nại được không, hạn khiếu nại, khiếu nại đang xử lý (để frontend hiện / ẩn nút). */
    ClaimEligibilityResponse getEligibility(Integer bookingId, Long customerUserId);

    /**
     * Gửi khiếu nại kèm ảnh / video (không bắt buộc, tối đa 10 tệp). Chỉ đơn FULL_PACKAGE (ERR_CLAIM_NOT_ALLOWED), đã xác
     * nhận quyết toán và còn trong claim_window_hours (ERR_CLAIM_WINDOW_CLOSED); đơn đang có khiếu nại chưa xử lý xong
     * → ERR_CLAIM_ALREADY_OPEN.
     */
    ClaimResponse create(Integer bookingId, String description, List<MultipartFile> files, Long customerUserId);

    /** Các khiếu nại của đơn, mới nhất trước. */
    List<ClaimResponse> getMyClaims(Integer bookingId, Long customerUserId);

    /** Khiếu nại không thuộc đơn → ERR_CLAIM_NOT_FOUND. */
    ClaimResponse getMyClaim(Integer bookingId, Integer claimId, Long customerUserId);

    /** Bổ sung minh chứng khi khiếu nại còn OPEN / INVESTIGATING (ERR_CLAIM_INVALID_STATUS), tổng tối đa 10 tệp. */
    ClaimResponse addEvidence(Integer bookingId, Integer claimId, List<MultipartFile> files, Long customerUserId);
}
