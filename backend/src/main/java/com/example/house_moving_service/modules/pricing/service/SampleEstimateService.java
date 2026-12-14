package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.dto.response.SampleEstimatesResponse;

import java.math.BigDecimal;

/** Giá ước lượng cho trang chủ (công khai): chỉ đọc bảng giá và tính, không ghi gì. */
public interface SampleEstimateService {

    SampleEstimatesResponse estimate(BigDecimal km);
}
