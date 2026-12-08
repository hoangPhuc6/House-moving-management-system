package com.example.house_moving_service.modules.voucher.service.impl;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherCheckResponse;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.VoucherCheckResult;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.service.VoucherCheckService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class VoucherCheckServiceImpl implements VoucherCheckService {

    private final VoucherRepository voucherRepository;
    private final VoucherEligibility voucherEligibility;

    @Override
    @Transactional(readOnly = true)
    public VoucherCheckResponse check(String code, ServiceMode serviceMode, Long userId) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        Voucher voucher = voucherRepository.findByCode(normalized).orElse(null);
        if (voucher == null) {
            return VoucherCheckResponse.builder()
                    .code(normalized)
                    .valid(false)
                    .result(VoucherCheckResult.NOT_FOUND)
                    .message(VoucherCheckResult.NOT_FOUND.getMessage())
                    .build();
        }

        VoucherEligibility.Assessment assessment = voucherEligibility.assess(voucher, serviceMode, userId);
        VoucherCheckResult result = assessment.result();
        return VoucherCheckResponse.builder()
                .code(voucher.getCode())
                .valid(result == VoucherCheckResult.VALID)
                .result(result)
                .message(result.getMessage())
                .name(voucher.getName())
                .description(voucher.getDescription())
                .discountType(voucher.getDiscountType())
                .discountValue(voucher.getDiscountValue())
                .maxDiscountAmount(voucher.getMaxDiscountAmount())
                .minOrderValue(voucher.getMinOrderValue())
                .serviceMode(voucher.getServiceMode())
                .endsAt(voucher.getEndsAt())
                .remainingForCustomer(assessment.remainingForCustomer())
                .remainingTotal(assessment.remainingTotal())
                .build();
    }
}
