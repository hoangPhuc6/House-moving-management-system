package com.example.house_moving_service.modules.voucher.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.service.VoucherService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** Kiểm mã voucher còn hiệu lực; khóa và giữ lượt khi đặt đơn. */
@Service
@RequiredArgsConstructor
public class VoucherServiceImpl implements VoucherService {

    private final VoucherRepository voucherRepository;
    private final VoucherEligibility voucherEligibility;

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
    public Voucher lockForBooking(String code, ServiceMode serviceMode, Long customerUserId) {
        String normalizedCode = normalize(code);
        // Khóa dòng trước rồi mới đếm lượt: đơn khác đang giữ lượt cuối phải commit / rollback xong mới tới lượt này
        Voucher voucher = voucherRepository.findByCodeWithLock(normalizedCode)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VOUCHER_NOT_FOUND, normalizedCode));
        String voucherCode = voucher.getCode();
        switch (voucherEligibility.assess(voucher, serviceMode, customerUserId).result()) {
            case VALID -> {
                return voucher;
            }
            case INACTIVE, NOT_STARTED, ENDED -> throw new AppException(ErrorCode.ERR_VOUCHER_EXPIRED, voucherCode);
            case WRONG_SERVICE_MODE -> throw new AppException(ErrorCode.ERR_VOUCHER_WRONG_SERVICE_MODE, voucherCode);
            case TOTAL_LIMIT_REACHED -> throw new AppException(ErrorCode.ERR_VOUCHER_LIMIT_REACHED);
            case CUSTOMER_LIMIT_REACHED ->
                    throw new AppException(ErrorCode.ERR_VOUCHER_CUSTOMER_LIMIT_REACHED, voucherCode);
            case NOT_FOUND -> throw new AppException(ErrorCode.ERR_VOUCHER_NOT_FOUND, voucherCode);
        }
        throw new IllegalStateException("Unhandled voucher check result");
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
