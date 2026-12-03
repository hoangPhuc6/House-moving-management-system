package com.example.house_moving_service.modules.quotation.enums;

/**
 * Trạng thái báo giá (quotations.status). Một đơn có tối đa 1 bản SENT và tối đa 1 bản ACCEPTED;
 * bản ACCEPTED mới nhất là báo giá đang có hiệu lực.
 */
public enum QuotationStatus {
    /** Đã gửi khách, chờ chấp nhận / từ chối. */
    SENT,
    /** Khách chấp nhận; bản ACCEPTED mới nhất là báo giá có hiệu lực. */
    ACCEPTED,
    /** Khách từ chối. */
    REJECTED,
    /** Bị thay bằng version mới (lập lại, hoặc version sau được chấp nhận). */
    SUPERSEDED,
    /** Quá valid_until mà đơn chưa cọc, hoặc khảo sát lại / hủy đơn. */
    EXPIRED
}
