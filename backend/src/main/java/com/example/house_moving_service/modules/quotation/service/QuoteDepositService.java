package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.modules.quotation.dto.response.DepositQuote;

import java.util.Optional;

/**
 * Phần báo giá dành cho phần thanh toán (P-06): khách quét QR chuyển cọc là chấp nhận báo giá đầu, không cần bấm
 * chấp nhận riêng.
 */
public interface QuoteDepositService {

    /**
     * Báo giá chờ cọc: bản mới nhất của đơn, có valid_until (bản đầu, không phải bản phát sinh / quyết toán),
     * đang SENT hoặc ACCEPTED. Không có thì empty.
     */
    Optional<DepositQuote> findDepositQuote(Integer bookingId);

    /**
     * Đã nhận cọc nên báo giá được chấp nhận. Người gọi phải đang giữ khóa dòng đơn (lockForUpdate) trong transaction.
     * Bản SENT → ACCEPTED (bản ACCEPTED cũ → SUPERSEDED), ghi final_amount vào đơn; bản đã ACCEPTED thì giữ nguyên.
     *
     * @param actorUserId Admin xác nhận tay; null = SePay tự xác nhận (nhật ký ghi SYSTEM)
     */
    void acceptOnDeposit(Integer bookingId, Integer quotationId, Long actorUserId);

    /**
     * Trước khi khách chuyển cọc: khung giờ còn đủ xe và người không. Đơn khác cọc trước lấy mất rồi thì báo 4011 để khách
     * đổi giờ, không chuyển tiền cho một chuyến không có xe.
     */
    void ensureSlotFree(Integer bookingId);
}
