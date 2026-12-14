package com.example.house_moving_service.modules.pricing.enums;

/**
 * Loại dòng báo giá, khớp kiểu quote_item_category của cột quotation_items.category
 * (DB lưu varchar theo tên enum).
 */
public enum QuoteItemCategory {
    /** Tiền xe theo bậc km, mỗi loại xe 1 dòng. */
    VEHICLE,
    /** Phí km vượt bán kính phục vụ, mỗi loại xe 1 dòng. */
    OUT_OF_AREA,
    /** Nhân công và ngoài giờ. */
    LABOR,
    /** Vật tư bán cho khách (thùng, băng keo...). */
    MATERIAL,
    /** Dịch vụ thêm (tháo lắp...). */
    SERVICE,
    /** Phụ phí (lầu, hẻm, khoản phát sinh...). */
    SURCHARGE
}
