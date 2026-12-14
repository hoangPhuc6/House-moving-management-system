package com.example.house_moving_service.modules.voucher.dto.request;

import com.example.house_moving_service.modules.voucher.enums.VoucherPeriod;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Bộ lọc danh sách voucher (query param), mọi field đều không bắt buộc. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoucherFilterRequest {

    // Tìm theo một phần mã hoặc tên, không phân biệt hoa thường
    private String keyword;

    private Boolean isActive;

    private VoucherPeriod period;
}
