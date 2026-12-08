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

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class VoucherCheckServiceImpl implements VoucherCheckService {

    private final VoucherRepository voucherRepository;
    private final Clock clock;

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

        long usedTotal = voucherRepository.countUsed(voucher.getId());
        long usedByCustomer = voucherRepository.countUsedByCustomerUser(voucher.getId(), userId);
        Integer remainingTotal = voucher.getUsageLimitTotal() == null
                ? null : (int) Math.max(0, voucher.getUsageLimitTotal() - usedTotal);
        int remainingForCustomer = (int) Math.max(0, voucher.getUsageLimitPerCustomer() - usedByCustomer);

        VoucherCheckResult result = evaluate(voucher, serviceMode, remainingTotal, remainingForCustomer);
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
                .remainingForCustomer(remainingForCustomer)
                .remainingTotal(remainingTotal)
                .build();
    }

    private VoucherCheckResult evaluate(Voucher voucher, ServiceMode serviceMode,
                                        Integer remainingTotal, int remainingForCustomer) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (!Boolean.TRUE.equals(voucher.getIsActive())) {
            return VoucherCheckResult.INACTIVE;
        }
        if (now.isBefore(voucher.getStartsAt())) {
            return VoucherCheckResult.NOT_STARTED;
        }
        if (now.isAfter(voucher.getEndsAt())) {
            return VoucherCheckResult.ENDED;
        }
        if (serviceMode != null && voucher.getServiceMode() != null && voucher.getServiceMode() != serviceMode) {
            return VoucherCheckResult.WRONG_SERVICE_MODE;
        }
        if (remainingTotal != null && remainingTotal == 0) {
            return VoucherCheckResult.TOTAL_LIMIT_REACHED;
        }
        if (remainingForCustomer == 0) {
            return VoucherCheckResult.CUSTOMER_LIMIT_REACHED;
        }
        return VoucherCheckResult.VALID;
    }
}
