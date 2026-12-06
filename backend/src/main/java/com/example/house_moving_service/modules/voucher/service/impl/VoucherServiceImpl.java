package com.example.house_moving_service.modules.voucher.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.service.VoucherService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** Kiểm mã voucher còn hiệu lực (dùng khi đặt đơn, Q-09). */
@Service
@RequiredArgsConstructor
public class VoucherServiceImpl implements VoucherService {

    private final VoucherRepository voucherRepository;

    @Override
    public Voucher getValidVoucher(String code) {
        String normalizedCode = normalize(code);
        Voucher voucher = voucherRepository.findByCode(normalizedCode)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VOUCHER_NOT_FOUND, normalizedCode));
        ensureActive(voucher, normalizedCode);
        return voucher;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Voucher lockValidVoucher(String code) {
        String normalizedCode = normalize(code);
        Voucher voucher = voucherRepository.findByCodeWithLock(normalizedCode)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VOUCHER_NOT_FOUND, normalizedCode));
        ensureActive(voucher, normalizedCode);
        return voucher;
    }

    @Override
    public Voucher getReference(Integer id) {
        return voucherRepository.getReferenceById(id);
    }

    private String normalize(String code) {
        return code.trim().toUpperCase();
    }

    // Kiểm tra hiệu lực thời gian và trạng thái
    private void ensureActive(Voucher voucher, String code) {
        LocalDateTime now = LocalDateTime.now();
        if (!Boolean.TRUE.equals(voucher.getIsActive())
                || now.isBefore(voucher.getStartsAt())
                || now.isAfter(voucher.getEndsAt())) {
            throw new AppException(ErrorCode.ERR_VOUCHER_EXPIRED, code);
        }
    }
}
