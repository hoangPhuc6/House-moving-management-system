package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateSettlementRequest;

/**
 * Leader gửi quyết toán sau khi giao. Tiền đổi (giờ thực tế, vật tư thực dùng, khoản thêm) thì lập version mới SENT chờ
 * khách xác nhận; không đổi thì số quyết toán là bản đang hiệu lực. Khách xác nhận qua CustomerSettlementService.
 */
public interface FieldSettlementService {

    /**
     * Chuyến không tồn tại → ERR_MOVING_SCHEDULE_NOT_FOUND; không phải Leader → ERR_MOVING_NOT_SUPERVISOR; chưa tới
     * nơi (field_stage khác ARRIVED) → ERR_MOVING_INVALID_STATUS; đồng hồ chờ đang chạy → ERR_MOVING_WAIT_RUNNING;
     * đơn trọn gói còn món đồ chưa ghi tình trạng lúc giao → ERR_MOVING_DROPOFF_INCOMPLETE; lỗi tính giá trả nguyên
     * mã 3xxx (ví dụ đổi giờ khác giờ hệ thống ghi mà thiếu lý do).
     */
    QuotationResponse send(Integer scheduleId, CreateSettlementRequest request, Long userId);
}
