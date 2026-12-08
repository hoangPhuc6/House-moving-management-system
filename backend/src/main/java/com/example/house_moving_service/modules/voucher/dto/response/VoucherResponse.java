package com.example.house_moving_service.modules.voucher.dto.response;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Voucher cho màn quản lý của Admin.
 *
 * @param usedCount số đơn đang giữ voucher (không tính đơn CANCELLED / EXPIRED)
 * @param locked    true khi đã có lượt dùng: mã, kiểu giảm, mức giảm, trần giảm, đơn tối thiểu, gói áp dụng
 *                  và ngày bắt đầu không sửa được nữa
 */
@Builder
public record VoucherResponse(
        Integer id,
        String code,
        String name,
        String description,
        DiscountType discountType,
        BigDecimal discountValue,
        BigDecimal maxDiscountAmount,
        BigDecimal minOrderValue,
        ServiceMode serviceMode,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        Integer usageLimitTotal,
        Integer usageLimitPerCustomer,
        Boolean isActive,
        long usedCount,
        boolean locked,
        Long createdById,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static VoucherResponse of(Voucher voucher, long usedCount) {
        return VoucherResponse.builder()
                .id(voucher.getId())
                .code(voucher.getCode())
                .name(voucher.getName())
                .description(voucher.getDescription())
                .discountType(voucher.getDiscountType())
                .discountValue(voucher.getDiscountValue())
                .maxDiscountAmount(voucher.getMaxDiscountAmount())
                .minOrderValue(voucher.getMinOrderValue())
                .serviceMode(voucher.getServiceMode())
                .startsAt(voucher.getStartsAt())
                .endsAt(voucher.getEndsAt())
                .usageLimitTotal(voucher.getUsageLimitTotal())
                .usageLimitPerCustomer(voucher.getUsageLimitPerCustomer())
                .isActive(voucher.getIsActive())
                .usedCount(usedCount)
                .locked(usedCount > 0)
                .createdById(voucher.getCreatedBy() == null ? null : voucher.getCreatedBy().getId())
                .createdAt(voucher.getCreatedAt())
                .updatedAt(voucher.getUpdatedAt())
                .build();
    }
}
