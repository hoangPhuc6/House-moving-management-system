package com.example.house_moving_service.modules.pricing.dto.response;

import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Giá ước lượng cho trang chủ, tính bằng engine theo bảng giá hiện tại với bộ giả định cố định ở backend.
 *
 * @param km         quãng đường khách nhập ở ô tạm tính
 * @param byDistance giá tạm tính theo quãng đường; null nếu bảng giá thiếu xe hoặc dịch vụ của bộ giả định
 * @param packageKm  quãng đường dùng cho các gói mẫu
 * @param packages   giá các gói mẫu; gói nào bảng giá thiếu xe hoặc dịch vụ thì không có trong danh sách
 */
@Builder
public record SampleEstimatesResponse(
        BigDecimal km,
        SampleEstimate byDistance,
        BigDecimal packageKm,
        List<SampleEstimate> packages
) {

    /**
     * Giá của một bộ giả định.
     *
     * @param assumptions các giả định, mỗi dòng một ý, để hiện cho khách
     * @param finalAmount tổng tiền theo engine
     * @param lines       các dòng báo giá, để khách xem cách tính
     */
    @Builder
    public record SampleEstimate(
            String code,
            String name,
            String description,
            List<String> assumptions,
            BigDecimal finalAmount,
            List<Line> lines
    ) {
    }
}
