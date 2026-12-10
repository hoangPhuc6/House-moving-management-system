package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;

/**
 * Bản phát sinh tại điểm đi và bản quyết toán (trưởng nhóm lập), dành cho module vận chuyển (M7) và kho (M8).
 * Tính bằng QuotePricingService.reprice từ bản ACCEPTED mới nhất: giữ giá dòng cũ, giữ giảm giá và cọc.
 * Version mới ở SENT, không có hạn (valid_until = null); khách chấp nhận qua API báo giá của khách.
 */
public interface QuoteRevisionService {

    /**
     * Bản phát sinh tại điểm đi (đơn ASSIGNED / IN_TRANSIT). Khoản phát sinh ngoài bảng giá đưa vào
     * {@code changes.offCatalog()} với category SURCHARGE, bắt buộc note.
     * Đơn chưa có bản ACCEPTED → ERR_QUOTATION_NO_EFFECTIVE (6008); lỗi tính giá trả nguyên mã 3xxx.
     */
    QuotationResponse revise(Integer bookingId, QuoteChanges changes, Long actorUserId, String note);

    /**
     * Như {@link #revise(Integer, QuoteChanges, Long, String)}; settlement = true là bản quyết toán sau khi giao
     * (đơn IN_TRANSIT / PENDING_PAYMENT_OR_CLAIM): giờ thực tế (hours, recordedHours, hoursReason), vật tư thực dùng
     * qua quantityChanges. Thay đổi không làm đổi tiền thì không lập version mới mà trả bản ACCEPTED hiện tại
     * (đó là số quyết toán); các bản SENT / REJECTED lập sau bản đó → SUPERSEDED.
     */
    QuotationResponse revise(Integer bookingId, QuoteChanges changes, Long actorUserId, String note, boolean settlement);
}
