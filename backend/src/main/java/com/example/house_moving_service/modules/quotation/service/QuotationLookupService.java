package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;

import java.util.Optional;

/**
 * Đọc báo giá cho module khác: giữ xe, người (M6), xuất vật tư (M8), cọc và tiền cuối (M9), khiếu nại (M11).
 */
public interface QuotationLookupService {

    /** Báo giá đang có hiệu lực = bản ACCEPTED mới nhất của đơn, kèm các dòng theo thứ tự; chưa có → empty. */
    Optional<EffectiveQuotation> findEffective(Integer bookingId);

    /**
     * Đơn còn bản phát sinh chờ khách (SENT, lập sau cọc nên valid_until = null) không. Vận chuyển chặn bắt đầu chuyến
     * khi true.
     */
    boolean hasPendingRevision(Integer bookingId);
}
