package com.example.house_moving_service.modules.catalog.enums;

/**
 * Nhóm phí của loại dịch vụ theo mô hình giá cũ: quyết định khoản tiền nằm ở dòng nào trong bảng phân rã chi phí.
 *
 * @deprecated Schema mới không còn cột service_types.fee_category; báo giá mới dùng loại dòng
 * {@link com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory}. Còn giữ vì engine giá cũ
 * (phần đặt đơn, phần báo giá) và SurchargePricingResolver (phụ phí hiện trường) đang dùng; xóa khi các chỗ đó chuyển xong.
 */
@Deprecated(forRemoval = true)
public enum FeeCategory {
    TRANSPORT,
    LABOR,
    TECHNICAL,
    MATERIAL,
    TERRAIN
}
