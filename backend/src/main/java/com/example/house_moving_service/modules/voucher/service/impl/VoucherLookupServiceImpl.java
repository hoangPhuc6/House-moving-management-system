package com.example.house_moving_service.modules.voucher.service.impl;

import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.service.VoucherLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class VoucherLookupServiceImpl implements VoucherLookupService {

    private final VoucherRepository voucherRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<VoucherDiscountRule> findRule(Integer voucherId) {
        if (voucherId == null) {
            return Optional.empty();
        }
        return voucherRepository.findById(voucherId).map(VoucherLookupServiceImpl::toRule);
    }

    @Override
    public BigDecimal discountFor(VoucherDiscountRule rule, BigDecimal amount) {
        return rule == null ? BigDecimal.ZERO : rule.discountFor(amount);
    }

    private static VoucherDiscountRule toRule(Voucher voucher) {
        return VoucherDiscountRule.builder()
                .code(voucher.getCode())
                .discountType(voucher.getDiscountType())
                .discountValue(voucher.getDiscountValue())
                .maxDiscountAmount(voucher.getMaxDiscountAmount())
                .minOrderValue(voucher.getMinOrderValue())
                .build();
    }
}
