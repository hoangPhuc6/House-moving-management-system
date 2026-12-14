package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;

/**
 * Đọc bảng giá hiện tại từ DB thành {@link PriceBook} để đưa vào engine tính giá.
 * Các phần cần tính giá (xem trước báo giá, báo giá chính thức, gói chỉ thuê xe, phí chờ...) dùng chung.
 */
public interface PriceBookLoader {

    /**
     * Bảng giá đầy đủ: cấu hình giá, mọi dịch vụ, mọi loại xe kèm bậc giá.
     * Gồm cả mục đã tắt để engine báo lỗi "đã ngừng hoạt động" thay vì "không tìm thấy".
     */
    PriceBook load();
}
