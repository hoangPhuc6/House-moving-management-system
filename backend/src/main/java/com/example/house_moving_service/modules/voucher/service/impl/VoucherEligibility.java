package com.example.house_moving_service.modules.voucher.service.impl;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.VoucherCheckResult;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Kiểm một voucher còn dùng được cho khách không. Dùng chung cho API khách kiểm mã và lúc đặt đơn, để hai bên báo
 * cùng một lý do. Lúc đặt đơn phải gọi sau khi đã khóa dòng voucher thì số lượt đếm mới đúng.
 */
@Component
@RequiredArgsConstructor
public class VoucherEligibility {

    private final VoucherRepository voucherRepository;
    private final Clock clock;

    /**
     * Kiểm theo thứ tự: đang bật → trong thời gian hiệu lực → đúng gói (khi có {@code serviceMode})
     * → còn lượt tổng → còn lượt của khách.
     *
     * @param serviceMode    gói khách định đặt; null = bỏ qua bước kiểm gói
     * @param customerUserId users.id của khách, dùng đếm lượt của khách
     */
    public Assessment assess(Voucher voucher, ServiceMode serviceMode, Long customerUserId) {
        long usedTotal = voucherRepository.countUsed(voucher.getId());
        long usedByCustomer = voucherRepository.countUsedByCustomerUser(voucher.getId(), customerUserId);
        Integer remainingTotal = voucher.getUsageLimitTotal() == null
                ? null : (int) Math.max(0, voucher.getUsageLimitTotal() - usedTotal);
        int remainingForCustomer = (int) Math.max(0, voucher.getUsageLimitPerCustomer() - usedByCustomer);
        return new Assessment(result(voucher, serviceMode, remainingTotal, remainingForCustomer),
                remainingTotal, remainingForCustomer);
    }

    private VoucherCheckResult result(Voucher voucher, ServiceMode serviceMode,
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

    /**
     * @param remainingTotal       số lượt còn lại của cả chương trình; null = không giới hạn
     * @param remainingForCustomer số lượt khách này còn dùng được
     */
    public record Assessment(VoucherCheckResult result, Integer remainingTotal, int remainingForCustomer) {
    }
}
